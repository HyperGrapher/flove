-- M09: the Test partner bot can rate its day (with a mood and one line), send a nudge and send an appreciation
-- (docs/plan/M09-tonight-and-rituals.md, M04a bot rules). Replaces the dispatch of 20261224100100_dev_respond_pending.sql
-- and keeps every branch of it.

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

    -- The partner's Tonight: a mood, a day rating and one line. Once per couple day; a second run does nothing.
    when 'send_feeling' then
      if (public.tonight_state() ->> 'my_rating') is not null then
        return jsonb_build_object('action', 'send_feeling', 'result', 'nothing_pending');
      end if;
      perform public.rate_day(coalesce((p_args ->> 'rating')::int, 3), 'Test partner line',
                              coalesce(p_args ->> 'mood', 'tired'));
      return jsonb_build_object('action', 'send_feeling', 'result', 'ok');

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
