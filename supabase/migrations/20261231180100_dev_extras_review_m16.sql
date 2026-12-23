-- M16 review: the Test partner bot finishes a late check-in too (H1), can leave one from last week, and fills its cup per couple.

create function private.dev_checkin_answers(p_checkin jsonb, p_tried text) returns jsonb
language sql immutable set search_path = ''
as $$
  select jsonb_object_agg(k #>> '{question,key}', case k #>> '{question,kind}'
      when 'hearts' then jsonb_build_object('n', 5 - (n % 3)::int)
      when 'experiment' then jsonb_build_object('tried', coalesce(p_tried, 'yes'))
      else jsonb_build_object('text', case k #>> '{question,key}'
        when 'moment' then 'Falling asleep laughing on Friday''s call.'
        when 'hard' then 'Missing you more than usual this week.'
        else 'One long call without looking at the clock.' end) end)
  from jsonb_array_elements(p_checkin -> 'cards') with ordinality as x(k, n)
$$;

create or replace function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  v_today date := private.couple_day_at(v_couple, now());
  v_checkin jsonb;
  v_late public.checkins;
  v_answers jsonb;
  v_row record;
  v_done int := 0;
  v_titles text[] := array['See the northern lights', 'Learn to make baklava', 'Sleep under the stars', 'Take a night train',
                           'Dance in the rain'];
begin
  case p_action
    -- This week's check-in, with a Yes about our experiment when it asks (args: tried).
    when 'do_checkin' then
      -- last week's first, when I finished it and it still waits for the bot
      select public.get_checkin(c.id) into v_checkin from public.checkins c
      where c.couple_id = v_couple and private.checkin_late_until(c) > now()
        and not exists (select 1 from public.checkin_players p where p.checkin_id = c.id and p.user_id = p_bot and p.done_at is not null);
      v_checkin := coalesce(v_checkin, public.start_or_get_checkin());
      if v_checkin ->> 'mine_done_at' is not null then
        return jsonb_build_object('action', 'do_checkin', 'result', 'nothing_pending');
      end if;
      v_answers := private.dev_checkin_answers(v_checkin, p_args ->> 'tried');
      perform public.answer_checkin((v_checkin ->> 'id')::uuid, v_answers, true);
      return jsonb_build_object('action', 'do_checkin', 'result', 'ok');

    -- Last week's check-in, finished by the bot yesterday, so I can see what a late one looks like without waiting for Monday.
    when 'late_checkin' then
      insert into public.checkins (couple_id, week, monday, started_by)
      values (v_couple, to_char(v_today - 7, 'IYYY"-W"IW'), date_trunc('week', v_today - 7)::date, p_bot)
      on conflict (couple_id, week) do nothing;
      select c.* into v_late from public.checkins c where c.couple_id = v_couple and c.week = to_char(v_today - 7, 'IYYY"-W"IW');
      if exists (select 1 from public.checkin_players p where p.checkin_id = v_late.id and p.done_at is not null) then
        return jsonb_build_object('action', 'late_checkin', 'result', 'nothing_pending');
      end if;
      insert into public.checkin_cards (checkin_id, question_key, position, question)
      select v_late.id, q ->> 'key', n, q - 'key'
      from public.explore_content x, jsonb_array_elements(x.body -> 'questions') with ordinality as y(q, n)
      where x.key = 'checkin' and not exists (select 1 from public.checkin_cards k where k.checkin_id = v_late.id);
      insert into public.checkin_answers (checkin_id, user_id, question_key, value)
      select v_late.id, p_bot, a.key, a.value from jsonb_each(private.dev_checkin_answers(public.get_checkin(v_late.id), null)) a
      on conflict (checkin_id, user_id, question_key) do nothing;
      insert into public.checkin_players (checkin_id, user_id, done_at) values (v_late.id, p_bot, now() - interval '1 day')
      on conflict (checkin_id, user_id) do update set done_at = excluded.done_at;
      perform private.emit(v_couple, p_bot, 'checkin_done', 'checkin', v_late.id, jsonb_build_object('week', v_late.week, 'both', false));
      return jsonb_build_object('action', 'late_checkin', 'result', 'ok');

    -- Votes on every idea I voted on, and on the first forty of the list: Yes to every idea whose number is not a multiple
    -- of three.
    when 'swipe_dates' then
      for v_row in
        select i.id, i.sort from public.date_ideas i
        where i.active and (public.is_premium(v_couple) or not i.premium)
          and not exists (select 1 from public.date_idea_votes v where v.couple_id = v_couple and v.idea_id = i.id and v.user_id = p_bot)
          and (i.sort <= 40 or exists (select 1 from public.date_idea_votes v
                                       where v.couple_id = v_couple and v.idea_id = i.id and v.user_id = p_caller))
        order by i.sort
      loop
        perform public.vote_date_idea(v_row.id, case when v_row.sort % 3 = 0 then 'maybe' else 'yes' end);
        v_done := v_done + 1;
      end loop;
      return jsonb_build_object('action', 'swipe_dates', 'result', case when v_done = 0 then 'nothing_pending' else 'ok' end, 'count', v_done);

    when 'fill_cup' then
      perform public.save_cup_result('{"time_together": 4, "kind_words": 3, "touch_or_voice": 4, "little_surprises": 5,
        "help_with_things": 2, "support_for_goals": 3, "play_and_laughter": 3}');
      return jsonb_build_object('action', 'fill_cup', 'result', 'ok');

    when 'add_bucket' then
      perform public.add_bucket_item(coalesce(p_args ->> 'title', v_titles[1 + (
        select count(*) from public.bucket_items b where b.couple_id = v_couple and b.created_by = p_bot)::int % 5]));
      return jsonb_build_object('action', 'add_bucket', 'result', 'ok');

    else
      return private.dev_run_action_m15(p_caller, p_bot, p_action, p_args);
  end case;
end
$$;

create or replace function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language plpgsql set search_path = ''
as $$
declare
  v_actions text[] := private.dev_pending_actions_m15(p_caller, p_bot);
  v_couple uuid := private.my_couple_id();
begin
  if exists (select 1 from public.checkins c join public.checkin_players p on p.checkin_id = c.id and p.user_id = p_caller and p.done_at is not null
             where c.couple_id = v_couple and c.completed_at is null
               and (c.week = to_char(private.couple_day_at(v_couple, now()), 'IYYY"-W"IW') or private.checkin_late_until(c) > now())) then
    v_actions := array_append(v_actions, 'do_checkin');
  end if;
  if exists (select 1 from public.date_idea_votes v join public.date_ideas i on i.id = v.idea_id and i.active
             where v.couple_id = v_couple and v.user_id = p_caller and (public.is_premium(v_couple) or not i.premium)
               and not exists (select 1 from public.date_idea_votes b where b.couple_id = v_couple and b.idea_id = v.idea_id and b.user_id = p_bot)) then
    v_actions := array_append(v_actions, 'swipe_dates');
  end if;
  if exists (select 1 from public.cup_results r where r.couple_id = v_couple and r.user_id = p_caller)
     and not exists (select 1 from public.cup_results r where r.couple_id = v_couple and r.user_id = p_bot) then
    v_actions := array_append(v_actions, 'fill_cup');
  end if;
  return v_actions;
end
$$;

revoke execute on function private.dev_checkin_answers(jsonb, text) from public, anon, authenticated;
