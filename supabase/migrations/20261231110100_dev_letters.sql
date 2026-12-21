-- M12: the Test partner bot writes a letter to me (docs/plan/M12-letters.md, docs/plan/M04a-solo-testing.md). Replaces the
-- dispatch of 20261231100100_dev_memories.sql and keeps every branch of it. Dev only: every entry point is
-- `private.require_tester`. "Do everything" sends a letter while the bot has none of mine unopened.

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
  v_memory uuid;
  v_photo uuid;
  v_letter uuid;
  v_sealed jsonb;
  v_occasion text;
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

    -- The partner creates a memory with its own side. Returns the id, so the phone can upload a photo into
    -- `{couple}/memories/{id}/` and attach it with add_memory_photo (the path must name the memory).
    when 'add_memory' then
      v_memory := public.create_memory(coalesce(p_args ->> 'title', 'Test partner memory'), null, 'Test place',
                                       'Test partner side');
      return jsonb_build_object('action', 'add_memory', 'result', 'ok', 'memory_id', v_memory);

    -- Attaches a photo the phone uploaded for one of the bot's memories (args: memory_id, path, width, height).
    when 'add_memory_photo' then
      v_photo := public.add_memory_photo((p_args ->> 'memory_id')::uuid, p_args ->> 'path',
                                         (p_args ->> 'width')::int, (p_args ->> 'height')::int);
      return jsonb_build_object('action', 'add_memory_photo', 'result', 'ok', 'photo_id', v_photo);

    -- Writes the partner's side on every memory of the couple that it has not written on yet.
    when 'react_memory' then
      for v_row in
        select m.id
        from public.memories m
        where m.couple_id = private.my_couple_id()
          and not exists (select 1 from public.memory_sides s where s.memory_id = m.id and s.user_id = p_bot)
      loop
        perform public.set_memory_side(v_row.id, 'Test partner side');
        v_done := v_done + 1;
      end loop;
      return jsonb_build_object('action', 'react_memory', 'result', case when v_done = 0 then 'nothing_pending' else 'ok' end,
                                'count', v_done);

    -- The partner writes and seals a letter to me. Args: occasion (default cant_sleep: it waits for my feeling),
    -- minutes (for a date or anniversary letter, default 10). Returns the id and the status it reached.
    when 'send_letter' then
      v_occasion := coalesce(p_args ->> 'occasion', 'cant_sleep');
      v_letter := public.create_letter_draft(v_occasion, 'Test partner letter', 'Test partner letter text',
        case when v_occasion in ('date', 'anniversary')
          then now() + make_interval(mins => coalesce((p_args ->> 'minutes')::int, 10))
          else null end);
      v_sealed := public.seal_letter(v_letter);
      return jsonb_build_object('action', 'send_letter', 'result', 'ok', 'letter_id', v_letter,
                                'status', v_sealed ->> 'status');

    else
      raise exception 'FLOVE:INVALID:action';
  end case;
end
$$;

revoke execute on function private.dev_run_action(uuid, uuid, text, jsonb) from public, anon, authenticated;

-- "Do everything pending" also writes the partner's side on memories it has not answered, and sends a letter when the
-- bot has none of mine that I have not opened yet.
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
  if v_couple is not null and exists (
    select 1 from public.memories m
    where m.couple_id = v_couple
      and not exists (select 1 from public.memory_sides s where s.memory_id = m.id and s.user_id = p_bot)
  ) then
    v_actions := array_append(v_actions, 'react_memory');
  end if;
  if v_couple is not null and not exists (
    select 1 from public.letters l
    where l.couple_id = v_couple and l.from_user = p_bot and l.to_user = p_caller and l.status <> 'opened'
  ) then
    v_actions := array_append(v_actions, 'send_letter');
  end if;
  return v_actions;
end
$$;
