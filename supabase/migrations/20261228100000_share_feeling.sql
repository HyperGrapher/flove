-- M09 review 2026-12-19 (docs/reviews/review-M09-2026-12-19.md): Share your feeling, separate from Rate the day.
-- A feeling is a `moods` row that is active for 12 hours or until the next couple day starts, whichever comes first.
-- `rate_day` keeps its signature (the published dev APK still sends p_mood) but ignores the mood. Forward-only.

alter table public.moods add column cleared_at timestamptz;

-- The active feeling of a user: the latest row that is not cleared and not expired.
create function private.active_feeling(p_user uuid, p_couple uuid) returns public.moods
language sql stable security definer set search_path = ''
as $$
  select m.* from public.moods m
  where m.couple_id = p_couple and m.user_id = p_user and m.cleared_at is null
    and now() < least(m.created_at + interval '12 hours', private.couple_next_day_start_at(p_couple, m.created_at))
  order by m.created_at desc
  limit 1
$$;
revoke execute on function private.active_feeling(uuid, uuid) from public, anon, authenticated;

create function private.feeling_json(p_mood public.moods) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select case when p_mood.id is null then null
    else jsonb_build_object(
      'mood', p_mood.mood, 'created_at', p_mood.created_at,
      'expires_at', least(p_mood.created_at + interval '12 hours',
                          private.couple_next_day_start_at(p_mood.couple_id, p_mood.created_at))) end
$$;
revoke execute on function private.feeling_json(public.moods) from public, anon, authenticated;

create function public.feelings_state() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_mine public.moods;
  v_theirs public.moods;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_mine := private.active_feeling(v_me, v_couple);
  v_theirs := private.active_feeling(private.partner_id(v_couple), v_couple);
  return jsonb_build_object('mine', private.feeling_json(v_mine), 'partner', private.feeling_json(v_theirs));
end
$$;

-- Ends my active feeling at once. Silent: no feed row, no push; the partner's phone only refreshes.
create function public.clear_mood() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  perform 1 from public.couples where id = v_couple for update;
  update public.moods set cleared_at = now() where couple_id = v_couple and user_id = v_me and cleared_at is null;
  perform private.emit(v_couple, v_me, 'mood_cleared', null, null, '{}'::jsonb, true);
  return public.feelings_state();
end
$$;

-- Sharing locks the couple row like the other writers and keeps the mood in the event payload.
create or replace function private.set_mood(p_mood text, p_note text, p_with_day boolean) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_id uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_mood is null or p_mood not in ('happy', 'sad', 'stressed', 'tired', 'excited', 'calm', 'anxious', 'loved',
                                      'miss_you', 'cant_sleep', 'bad_day', 'need_boost') then
    raise exception 'FLOVE:INVALID:mood';
  end if;
  if char_length(p_note) > 280 then
    raise exception 'FLOVE:INVALID:note';
  end if;
  perform 1 from public.couples where id = v_couple for update;
  -- clock_timestamp(): two shares in one transaction (tests) still order, the newest wins
  insert into public.moods (couple_id, user_id, mood, note, created_at)
  values (v_couple, v_me, p_mood, nullif(btrim(p_note), ''), clock_timestamp())
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'mood_set', 'mood', v_id, jsonb_build_object('mood', p_mood));
  return v_id;
end
$$;

-- "Ask how they are": at most once an hour per sender.
create function public.ask_feeling() returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  perform 1 from public.couples where id = v_couple for update;
  if exists (
    select 1 from public.feed_events e
    where e.couple_id = v_couple and e.actor_id = v_me and e.type = 'feeling_asked'
      and e.created_at > now() - interval '1 hour'
  ) then
    raise exception 'FLOVE:LIMIT_REACHED:ask_pace';
  end if;
  perform private.emit(v_couple, v_me, 'feeling_asked', null, null, '{}'::jsonb);
  return true;
end
$$;

-- Push types: the ask opens Home with the feeling sheet.
alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('feeling_asked', 'notif_feeling_asked_title', 'notif_feeling_asked_body', 'feeling', false);

-- The mood travels in the push arguments, so the phone can write "Deniz is feeling tired".
create or replace function private.enqueue_push() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_push private.push_types;
  v_recipient uuid;
  v_actor_name text;
  v_pref boolean;
  v_status text;
  v_key text;
  v_link text;
  v_collapse text;
  v_args jsonb;
  v_id uuid;
begin
  select pt.* into v_push from private.push_types pt where pt.type = new.type;
  if not found then
    return new;
  end if;

  select p.display_name into v_actor_name from public.profiles p where p.id = new.actor_id;
  v_link := case
    when new.type = 'thread_message' then
      case when new.subject_type = 'question' and new.subject_id is not null
        then 'flove://open/question/' || new.subject_id::text
        else 'flove://open/home' end
    else 'flove://open/' || v_push.open_target
      || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end
  end;
  v_collapse := case
    when new.type = 'thread_message' and new.subject_id is not null then 'thread:' || new.subject_id::text
    else new.type end;
  v_args := case when new.actor_id is null then '{}'::jsonb
                 else jsonb_build_object('name', coalesce(v_actor_name, '')) end;
  if new.type = 'mood_set' and new.payload ? 'mood' then
    v_args := v_args || jsonb_build_object('mood', new.payload ->> 'mood');
  end if;

  for v_recipient in
    select cm.user_id
    from public.couple_members cm
    where cm.couple_id = new.couple_id and cm.left_at is null and cm.user_id is distinct from new.actor_id
  loop
    v_key := case new.type
      when 'question_answered' then 'question_answered:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      when 'new_day' then 'new_day:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      else new.type || ':' || new.id::text || ':' || v_recipient::text
    end;

    select (n.types ->> new.type)::boolean into v_pref
    from public.notification_prefs n where n.user_id = v_recipient;
    v_status := case when coalesce(v_pref, true) then 'pending' else 'skipped' end;

    insert into public.notification_outbox (
      user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
      silent, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, new.type, v_push.title_key, v_push.body_key, v_args,
      v_link, v_collapse, private.quiet_now(v_recipient, now()), v_key, v_status, now()
    )
    on conflict (dedupe_key) do nothing
    returning id into v_id;

    if v_id is not null and v_status = 'pending' then
      perform private.post_push(v_id);
    end if;
  end loop;
  return new;
end
$$;

-- Rate the day without a mood: signature kept, p_mood ignored.
create or replace function public.rate_day(p_rating int, p_line text default null, p_mood text default null) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_day date;
  v_line text := nullif(btrim(p_line), '');
  v_mine public.day_ratings;
  v_theirs public.day_ratings;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_rating is null or p_rating not between 1 and 5 then
    raise exception 'FLOVE:INVALID:rating';
  end if;
  if char_length(v_line) > 280 then
    raise exception 'FLOVE:INVALID:line';
  end if;
  perform 1 from public.couples where id = v_couple for update;
  v_day := private.couple_day_at(v_couple, now());
  v_partner := private.partner_id(v_couple);
  select * into v_mine from public.day_ratings where couple_id = v_couple and user_id = v_me and day = v_day;
  select * into v_theirs from public.day_ratings where couple_id = v_couple and user_id = v_partner and day = v_day;

  if v_mine.id is not null and v_theirs.id is not null then
    raise exception 'FLOVE:CONFLICT';
  end if;

  if v_mine.id is null then
    insert into public.day_ratings (couple_id, user_id, day, rating, line)
    values (v_couple, v_me, v_day, p_rating, v_line);
    perform private.emit(v_couple, v_me, 'day_rated', null, null, '{}'::jsonb);
    if v_theirs.id is not null then
      perform private.emit(v_couple, v_me, 'ritual_completed', null, null, '{}'::jsonb);
    end if;
  else
    update public.day_ratings set rating = p_rating, line = v_line where id = v_mine.id;
  end if;
  return public.tonight_state();
end
$$;

-- Tonight no longer returns moods (Home reads feelings_state).
create or replace function public.tonight_state() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_day date;
  v_mine public.day_ratings;
  v_theirs public.day_ratings;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_partner := private.partner_id(v_couple);
  v_day := private.couple_day_at(v_couple, now());
  select * into v_mine from public.day_ratings where couple_id = v_couple and user_id = v_me and day = v_day;
  select * into v_theirs from public.day_ratings where couple_id = v_couple and user_id = v_partner and day = v_day;
  return jsonb_build_object(
    'day', v_day,
    'my_rating', case when v_mine.id is null then null
                 else jsonb_build_object('rating', v_mine.rating, 'line', v_mine.line, 'mood', null) end,
    'partner_rated', v_theirs.id is not null,
    'partner_rated_at', v_theirs.created_at,
    'partner_rating', case when v_mine.id is not null and v_theirs.id is not null
                      then jsonb_build_object('rating', v_theirs.rating, 'line', v_theirs.line) else null end
  );
end
$$;

revoke execute on function public.feelings_state(), public.clear_mood(), public.ask_feeling() from public, anon;
grant execute on function public.feelings_state(), public.clear_mood(), public.ask_feeling() to authenticated;

-- The test partner bot: share a feeling, ask, and "do everything" shares one while the bot shares none.
create or replace function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_set jsonb;
  v_item jsonb;
  v_done int := 0;
  v_theirs public.answers;
  v_choice int;
  v_row record;
  v_answered int;
  v_replied int;
begin
  case p_action
    when 'ping' then
      return jsonb_build_object('action', 'ping', 'result', 'ok');

    -- Answers every open question. Choice questions copy my answer when I already gave one (so you can see a match),
    -- otherwise the first option.
    when 'answer_daily' then
      v_set := public.get_today_set();
      for v_item in select * from jsonb_array_elements(v_set -> 'items') loop
        continue when (v_item ->> 'mine')::boolean;
        if v_item ->> 'kind' = 'write' then
          perform public.submit_answer((v_set ->> 'set_id')::uuid, (v_item ->> 'question_id')::uuid, null,
                                       'Test partner answer for ' || (v_item ->> 'key'));
        else
          select * into v_theirs from public.answers a
          where a.set_id = (v_set ->> 'set_id')::uuid and a.question_id = (v_item ->> 'question_id')::uuid
            and a.user_id = p_caller;
          v_choice := coalesce(v_theirs.choice, 0);
          perform public.submit_answer((v_set ->> 'set_id')::uuid, (v_item ->> 'question_id')::uuid, v_choice, null);
        end if;
        v_done := v_done + 1;
      end loop;
      return jsonb_build_object('action', 'answer_daily', 'result', case when v_done = 0 then 'nothing_pending' else 'ok' end,
                                'count', v_done);

    -- Writes one reply in every revealed question thread the partner has not written in.
    when 'react' then
      for v_row in
        select i.id as item_id
        from public.daily_set_items i
        join public.daily_sets s on s.id = i.set_id
        where s.couple_id = private.my_couple_id()
          and exists (select 1 from public.answers a where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = p_bot)
          and exists (select 1 from public.answers a where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = p_caller)
          and not exists (select 1 from public.thread_messages m
                          where m.subject_type = 'question' and m.subject_id = i.id and m.author_id = p_bot)
      loop
        perform public.post_thread_message('question', v_row.item_id, 'Test partner reply');
        v_done := v_done + 1;
      end loop;
      return jsonb_build_object('action', 'react', 'result', case when v_done = 0 then 'nothing_pending' else 'ok' end,
                                'count', v_done);

    -- The two response actions together: answer what is open, then reply in the threads.
    when 'respond_pending' then
      v_answered := (private.dev_run_action(p_caller, p_bot, 'answer_daily', p_args) ->> 'count')::int;
      v_replied := (private.dev_run_action(p_caller, p_bot, 'react', p_args) ->> 'count')::int;
      return jsonb_build_object('action', 'respond_pending',
                                'result', case when v_answered + v_replied = 0 then 'nothing_pending' else 'ok' end,
                                'answered', v_answered, 'replied', v_replied);

    -- The partner's Tonight: a day rating and one line, no mood. Once per couple day; a second run does nothing.
    when 'send_feeling' then
      if (public.tonight_state() ->> 'my_rating') is not null then
        return jsonb_build_object('action', 'send_feeling', 'result', 'nothing_pending');
      end if;
      perform public.rate_day(coalesce((p_args ->> 'rating')::int, 3), 'Test partner line');
      return jsonb_build_object('action', 'send_feeling', 'result', 'ok');

    -- Shares a feeling (args.mood, or a random one); "do everything" runs it while the bot shares none.
    when 'share_feeling' then
      perform public.set_mood(coalesce(p_args ->> 'mood', (array['happy', 'sad', 'stressed', 'tired', 'excited', 'calm',
        'anxious', 'loved', 'miss_you', 'cant_sleep', 'bad_day', 'need_boost'])[1 + floor(random() * 12)::int]));
      return jsonb_build_object('action', 'share_feeling', 'result', 'ok');

    -- Asks me how I am (the server's pace rule shows as an error).
    when 'ask_feeling' then
      perform public.ask_feeling();
      return jsonb_build_object('action', 'ask_feeling', 'result', 'ok');

    -- A nudge from the partner (the server's pacing rules apply and show as an error).
    when 'send_nudge' then
      perform public.send_nudge();
      return jsonb_build_object('action', 'send_nudge', 'result', 'ok');

    when 'send_appreciation' then
      perform public.send_appreciation(coalesce(p_args ->> 'body', 'Test partner appreciation'));
      return jsonb_build_object('action', 'send_appreciation', 'result', 'ok');

    else
      raise exception 'FLOVE:INVALID:action';
  end case;
end
$$;

revoke execute on function private.dev_run_action(uuid, uuid, text, jsonb) from public, anon, authenticated;

create or replace function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language plpgsql set search_path = ''
as $$
declare
  v_actions text[] := '{}';
  v_couple uuid := private.my_couple_id();
  v_set uuid;
begin
  select s.id into v_set from public.daily_sets s
  where s.couple_id = v_couple and s.day = private.couple_day_at(v_couple, now());
  if v_set is null or exists (
    select 1 from public.daily_set_items i
    where i.set_id = v_set and not exists (
      select 1 from public.answers a where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = p_bot)
  ) then
    v_actions := array_append(v_actions, 'answer_daily');
  end if;
  if exists (
    select 1 from public.daily_set_items i
    join public.daily_sets s on s.id = i.set_id
    where s.couple_id = v_couple
      and exists (select 1 from public.answers a where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = p_bot)
      and exists (select 1 from public.answers a where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = p_caller)
      and not exists (select 1 from public.thread_messages m
                      where m.subject_type = 'question' and m.subject_id = i.id and m.author_id = p_bot)
  ) then
    v_actions := array_append(v_actions, 'react');
  end if;
  if v_couple is not null and not exists (
    select 1 from public.day_ratings d
    where d.couple_id = v_couple and d.user_id = p_bot and d.day = private.couple_day_at(v_couple, now())
  ) then
    v_actions := array_append(v_actions, 'send_feeling');
  end if;
  if v_couple is not null and (private.active_feeling(p_bot, v_couple)).id is null then
    v_actions := array_append(v_actions, 'share_feeling');
  end if;
  return v_actions;
end
$$;
