-- M09 review fixes (docs/reviews/review-M09-2026-12-18.md): M1 couple lock, M2 reminder window, M4 appreciation text in
-- the feed, L1 one push for a Tonight save, L7 the bot's Tonight in "do everything", L9 null inputs, L11 SQL filter.
-- Forward-only: the functions of 20261226100000_rituals.sql are replaced, signatures stay.

-- L1: a mood given with a rating is stored and shown in the feed, but only the rating pushes.
create or replace function private.set_mood(p_mood text, p_note text, p_with_rating boolean) returns uuid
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
  insert into public.moods (couple_id, user_id, mood, note)
  values (v_couple, v_me, p_mood, nullif(btrim(p_note), ''))
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'mood_set', 'mood', v_id,
                       case when p_with_rating then jsonb_build_object('mood', p_mood, 'with_rating', true)
                            else jsonb_build_object('mood', p_mood) end);
  return v_id;
end
$$;
revoke execute on function private.set_mood(text, text, boolean) from public, anon, authenticated;

create or replace function public.set_mood(p_mood text, p_note text default null) returns uuid
language sql security definer set search_path = ''
as $$ select private.set_mood(p_mood, p_note, false) $$;

-- The push trigger skips a mood that came with a rating (the day_rated push follows in the same call).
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
  v_id uuid;
begin
  select pt.* into v_push from private.push_types pt where pt.type = new.type;
  if not found then
    return new;
  end if;
  if new.type = 'mood_set' and new.payload ? 'with_rating' then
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
      v_recipient, new.id, new.type, v_push.title_key, v_push.body_key,
      case when new.actor_id is null then '{}'::jsonb
           else jsonb_build_object('name', coalesce(v_actor_name, '')) end,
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

-- M1: the couple row is locked first, so two saves at the same moment run one after the other.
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
  if p_mood is not null and v_mine.mood is distinct from p_mood then
    perform private.set_mood(p_mood, null, true);
  end if;

  if v_mine.id is null then
    insert into public.day_ratings (couple_id, user_id, day, rating, line, mood)
    values (v_couple, v_me, v_day, p_rating, v_line, p_mood);
    perform private.emit(v_couple, v_me, 'day_rated', null, null, '{}'::jsonb);
    if v_theirs.id is not null then
      perform private.emit(v_couple, v_me, 'ritual_completed', null, null, '{}'::jsonb);
    end if;
  else
    update public.day_ratings set rating = p_rating, line = v_line, mood = p_mood where id = v_mine.id;
  end if;
  return public.tonight_state();
end
$$;

-- M1, M4, L9: locked, the text travels in the feed payload, a null body is a FLOVE error.
create or replace function public.send_appreciation(p_body text) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_day date;
  v_body text := btrim(p_body);
  v_count int;
  v_id uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if coalesce(char_length(v_body), 0) not between 1 and 280 then
    raise exception 'FLOVE:INVALID:body';
  end if;
  perform 1 from public.couples where id = v_couple for update;
  v_day := private.couple_day_at(v_couple, now());
  if not public.is_premium(v_couple) then
    select count(*)::int into v_count from public.appreciations
    where couple_id = v_couple and from_user = v_me and day = v_day;
    if v_count >= 5 then
      raise exception 'FLOVE:LIMIT_REACHED:appreciations';
    end if;
  end if;
  v_partner := private.partner_id(v_couple);
  insert into public.appreciations (couple_id, from_user, to_user, body, day)
  values (v_couple, v_me, v_partner, v_body, v_day)
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'appreciation_sent', 'appreciation', v_id, jsonb_build_object('body', v_body));
  return v_id;
end
$$;

create or replace function public.send_nudge() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_day date;
  v_last timestamptz;
  v_count int;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  perform 1 from public.couples where id = v_couple for update;
  v_day := private.couple_day_at(v_couple, now());
  select max(n.created_at) into v_last from public.nudges n where n.couple_id = v_couple and n.from_user = v_me;
  if v_last is not null and now() - v_last < interval '30 seconds' then
    raise exception 'FLOVE:LIMIT_REACHED:nudge_pace';
  end if;
  select count(*)::int into v_count from public.nudges n
  where n.couple_id = v_couple and n.from_user = v_me and n.day = v_day;
  if v_count >= 20 then
    raise exception 'FLOVE:LIMIT_REACHED:nudges';
  end if;
  insert into public.nudges (couple_id, from_user, day) values (v_couple, v_me, v_day);
  perform private.emit(v_couple, v_me, 'nudge_sent', null, null, '{}'::jsonb);
  return jsonb_build_object('sent_today', v_count + 1, 'limit', 20);
end
$$;

-- M2 + L11: a reminder is sent when the user's reminder moment (the latest one at or before now, in the user's time
-- zone) has passed and is less than 60 minutes old. The job runs every 15 minutes, so a late run or a 23:50 reminder
-- still goes out. The dedupe key keeps it to one per user and couple day. p_now is for tests.
drop function private.send_ritual_reminders();
create function private.send_ritual_reminders(p_now timestamptz default now()) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  r record;
  v_day date;
  v_partner_rated boolean;
  v_partner_name text;
  v_id uuid;
  v_count int := 0;
begin
  for r in
    select n.user_id, cm.couple_id
    from public.notification_prefs n
    join public.couple_members cm on cm.user_id = n.user_id and cm.left_at is null
    left join public.profiles p on p.id = n.user_id
    cross join lateral (select coalesce(p.timezone, 'UTC') as zone) z
    cross join lateral (
      select (case when c.cand > (p_now at time zone z.zone) then c.cand - interval '1 day' else c.cand end)
             at time zone z.zone as moment
      from (select (p_now at time zone z.zone)::date::timestamp + make_interval(mins => n.ritual_reminder) as cand) c
    ) m
    where n.ritual_reminder is not null
      and m.moment <= p_now
      and p_now - m.moment < interval '60 minutes'
  loop
    v_day := private.couple_day_at(r.couple_id, p_now);
    continue when exists (
      select 1 from public.day_ratings d
      where d.couple_id = r.couple_id and d.user_id = r.user_id and d.day = v_day
    );

    select exists (
             select 1 from public.day_ratings d
             where d.couple_id = r.couple_id and d.user_id <> r.user_id and d.day = v_day
           ),
           (select pr.display_name from public.couple_members pm join public.profiles pr on pr.id = pm.user_id
            where pm.couple_id = r.couple_id and pm.user_id <> r.user_id and pm.left_at is null limit 1)
      into v_partner_rated, v_partner_name;

    insert into public.notification_outbox (
      user_id, kind, title_key, body_key, body_args, open_link, collapse_key, silent, dedupe_key, status, next_attempt_at
    ) values (
      r.user_id, 'ritual_reminder', 'notif_ritual_reminder_title',
      case when v_partner_rated then 'notif_ritual_reminder_partner_body' else 'notif_ritual_reminder_body' end,
      case when v_partner_rated then jsonb_build_object('name', coalesce(v_partner_name, '')) else '{}'::jsonb end,
      'flove://open/tonight', 'ritual_reminder', private.quiet_now(r.user_id, p_now),
      'ritual_reminder:' || r.user_id::text || ':' || v_day::text, 'pending', now()
    )
    on conflict (dedupe_key) do nothing
    returning id into v_id;

    if v_id is not null then
      perform private.post_push(v_id);
      v_count := v_count + 1;
    end if;
  end loop;
  return v_count;
end
$$;
revoke execute on function private.send_ritual_reminders(timestamptz) from public, anon, authenticated;

-- L7: "Do everything pending" also runs the bot's Tonight (send_feeling) while the bot has not rated today.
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
  return v_actions;
end
$$;
