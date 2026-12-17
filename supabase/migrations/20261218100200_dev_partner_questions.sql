-- M05: the test partner answers the daily questions and replies in threads (docs/plan/M04a-solo-testing.md).
-- Replaces the two extension points of 20261217110000_dev_partner.sql and keeps every earlier branch.

-- What "Do everything pending" runs: answer_daily while the actor has unanswered questions today, react while there is
-- a revealed question thread the actor has not written in yet.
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
  return v_actions;
end
$$;

-- Runs as the partner (auth.uid() = p_bot): the same public functions the app calls.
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

    else
      raise exception 'FLOVE:INVALID:action';
  end case;
end
$$;
