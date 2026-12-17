-- M06: premium foundation (docs/design/07-premium.md 3) and the question history (premium).

-- Tester switch ------------------------------------------------------------------------------------------------------
-- Turns test premium on or off for the caller's couple. Only tester accounts may call it (FORBIDDEN otherwise), it never
-- overwrites a real Play subscription, and the partner's app hears about it through the `premium_changed` event.
create function public.set_test_premium(enabled boolean) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_couple uuid := private.my_couple_id();
  v_source text;
  v_new text;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select c.premium_source into v_source from public.couples c where c.id = v_couple for update;
  if v_source = 'play' then
    return jsonb_build_object('source', v_source, 'changed', false);
  end if;
  v_new := case when enabled then 'test' else 'none' end;
  if v_new = v_source then
    return jsonb_build_object('source', v_source, 'changed', false);
  end if;
  update public.couples set premium_source = v_new, premium_until = null where id = v_couple;
  perform private.emit(v_couple, v_me, 'premium_changed', 'couple', v_couple, jsonb_build_object('source', v_new));
  return jsonb_build_object('source', v_new, 'changed', true);
end
$$;
revoke execute on function public.set_test_premium(boolean) from public, anon;
grant execute on function public.set_test_premium(boolean) to authenticated;

-- Question history ---------------------------------------------------------------------------------------------------
-- Past days of the couple, newest first, with both answers of every question both of us answered. A question only one
-- of us answered stays hidden (the reveal rule). Premium only: PREMIUM_REQUIRED for free couples.
create function public.question_history(before_day date default null, max_sets int default 14) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_today date;
  v_limit int := least(greatest(coalesce(max_sets, 14), 1), 60);
  v_result jsonb;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if not public.is_premium(v_couple) then
    raise exception 'FLOVE:PREMIUM_REQUIRED';
  end if;
  v_today := private.couple_day_at(v_couple, now());
  select coalesce(jsonb_agg(day_row order by (day_row ->> 'day') desc), '[]'::jsonb) into v_result
  from (
    select jsonb_build_object(
      'set_id', s.id,
      'day', s.day,
      'items', (
        select jsonb_agg(jsonb_build_object(
          'item_id', i.id,
          'question_id', q.id,
          'key', q.key,
          'kind', q.kind,
          'depth', q.depth,
          'prompt', coalesce(tl.prompt, te.prompt),
          'options', case when tl.prompt is not null then to_jsonb(tl.options) else to_jsonb(te.options) end,
          'mine', jsonb_build_object('choice', am.choice, 'text', am.text_value),
          'theirs', jsonb_build_object('choice', at.choice, 'text', at.text_value)
        ) order by i.position)
        from public.daily_set_items i
        join public.questions q on q.id = i.question_id
        join public.answers am on am.set_id = i.set_id and am.question_id = i.question_id and am.user_id = v_me
        join public.answers at on at.set_id = i.set_id and at.question_id = i.question_id and at.user_id <> v_me
        left join public.question_texts tl on tl.question_id = q.id
          and tl.locale = (select p.locale from public.profiles p where p.id = v_me)
        left join public.question_texts te on te.question_id = q.id and te.locale = 'en'
        where i.set_id = s.id
      )
    ) as day_row
    from public.daily_sets s
    where s.couple_id = v_couple
      and s.day < v_today
      and (before_day is null or s.day < before_day)
      and exists (
        select 1 from public.daily_set_items i
        where i.set_id = s.id
          and exists (select 1 from public.answers a where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = v_me)
          and exists (select 1 from public.answers a where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id <> v_me)
      )
    order by s.day desc
    limit v_limit
  ) days;
  return v_result;
end
$$;
revoke execute on function public.question_history(date, int) from public, anon;
grant execute on function public.question_history(date, int) to authenticated;
