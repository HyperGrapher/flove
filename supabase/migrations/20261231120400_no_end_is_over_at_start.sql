-- An event without an end is past as soon as it starts (Burak, 2026-12-22, D-209). next_together() of 20261231120200
-- kept such an event for two hours; this is that function with the one change.
create or replace function public.next_together()
returns table (event_id uuid, title text, kind text, all_day boolean, starts_at timestamptz, ends_at timestamptz)
language plpgsql stable security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_couple uuid := private.my_couple_id();
  v_tz text;
  v_now timestamptz := now();
  v_today date;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select c.timezone into v_tz from public.couples c where c.id = v_couple;
  v_today := (v_now at time zone v_tz)::date;

  return query
    select e.id, e.title, e.kind, e.all_day, o.starts_at, o.ends_at
    from public.events e
    cross join lateral (select greatest(v_today - 1, (e.starts_at at time zone v_tz)::date) as day) f
    cross join lateral private.event_occurrences(e, v_tz, f.day, f.day + 400) o
    where e.couple_id = v_couple and e.together and not e.hidden
      and (e.recurrence <> 'none' or coalesce(e.ends_at, e.starts_at) >= v_now - interval '1 day')
      and not exists (select 1 from public.event_responses r where r.event_id = e.id and r.status = 'no')
      and (case when e.all_day then o.occurrence >= v_today
                else coalesce(o.ends_at, o.starts_at) > v_now end)
    order by o.starts_at, e.id
    limit 1;
end
$$;
