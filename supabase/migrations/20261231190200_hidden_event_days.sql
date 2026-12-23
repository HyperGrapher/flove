-- M17: hidden_events() answers the day of an event in the couple's time zone instead of a moment (create or replace
-- keeps the grants of 20261231190000).
create or replace function public.hidden_events() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
begin
  perform private.require_user();
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  return coalesce((
    select jsonb_agg(jsonb_build_object('id', e.id, 'kind', e.kind, 'title', e.title, 'person_id', e.person_id,
                                        'day', (e.starts_at at time zone c.timezone)::date) order by e.starts_at, e.id)
    from public.events e join public.couples c on c.id = e.couple_id
    where e.couple_id = v_couple and e.auto and e.hidden), '[]'::jsonb);
end
$$;
