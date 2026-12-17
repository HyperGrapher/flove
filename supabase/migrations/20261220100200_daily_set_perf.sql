-- Review 2026-12-17, M2 + M3: cheaper daily sets.
-- fill_daily_set looked up "last seen" per question inside each of its four queries (625 questions x the couple's
-- whole history). It now reads the couple's history once. The selection rules are unchanged: unseen questions first,
-- one per kind and a depth mix when possible, then the least recently used; premium only for premium couples.

create or replace function private.fill_daily_set(p_couple uuid, p_set uuid, p_premium boolean) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_kinds text[] := array['guess', 'pick_one', 'yes_no', 'write'];
  v_depths int[] := array[1, 1, 2, 3];
  v_chosen uuid[] := '{}';
  v_seen_ids uuid[];
  v_seen_days date[];
  v_q uuid;
  v_i int;
begin
  select coalesce(array_agg(x.question_id), '{}'), coalesce(array_agg(x.last_day), '{}')
    into v_seen_ids, v_seen_days
  from (
    select i.question_id, max(s.day) as last_day
    from public.daily_set_items i
    join public.daily_sets s on s.id = i.set_id
    where s.couple_id = p_couple and s.id <> p_set
    group by i.question_id
  ) x;

  for v_i in 1..4 loop
    select q.id into v_q
    from public.questions q
    left join unnest(v_seen_ids, v_seen_days) as seen(question_id, last_day) on seen.question_id = q.id
    where q.active and (not q.premium or p_premium) and q.id <> all (v_chosen)
    order by (seen.last_day is not null), (q.kind <> v_kinds[v_i]), (q.depth <> v_depths[v_i]), seen.last_day, random()
    limit 1;
    exit when v_q is null;
    insert into public.daily_set_items (set_id, position, question_id) values (p_set, v_i, v_q);
    v_chosen := v_chosen || v_q;
  end loop;
end
$$;

-- Reads first and inserts only when today's set is missing, so a refresh (Home, catch-up, every realtime event)
-- is a plain read. Creation stays race-safe: the second partner's insert waits for the first one's transaction.
create or replace function public.get_today_set() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_day date;
  v_set uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_day := private.couple_day_at(v_couple, now());
  select s.id into v_set from public.daily_sets s where s.couple_id = v_couple and s.day = v_day;
  if v_set is null then
    insert into public.daily_sets (couple_id, day) values (v_couple, v_day)
    on conflict (couple_id, day) do nothing
    returning id into v_set;
    if v_set is not null then
      perform private.fill_daily_set(v_couple, v_set, public.is_premium(v_couple));
    else
      select s.id into v_set from public.daily_sets s where s.couple_id = v_couple and s.day = v_day;
    end if;
  end if;
  return private.daily_set_json(v_set, v_me);
end
$$;
