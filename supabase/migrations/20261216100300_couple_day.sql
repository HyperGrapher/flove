-- The shared couple day (docs/design/01-architecture.md 4.4): clients never compute "today".

create function private.couple_day_at(couple uuid, at_time timestamptz) returns date
language sql stable security definer set search_path = ''
as $$
  select ((at_time at time zone c.timezone) - make_interval(mins => c.day_start))::date
  from public.couples c where c.id = couple
$$;

create function private.couple_next_day_start_at(couple uuid, at_time timestamptz) returns timestamptz
language sql stable security definer set search_path = ''
as $$
  select ((private.couple_day_at(couple, at_time) + 1)::timestamp + make_interval(mins => c.day_start)) at time zone c.timezone
  from public.couples c where c.id = couple
$$;

create function public.couple_today(couple uuid) returns date
language plpgsql stable security definer set search_path = ''
as $$
begin
  if not private.is_member(couple) then
    raise exception 'FLOVE:NOT_MEMBER';
  end if;
  return private.couple_day_at(couple, now());
end
$$;

create function public.couple_next_day_start(couple uuid) returns timestamptz
language plpgsql stable security definer set search_path = ''
as $$
begin
  if not private.is_member(couple) then
    raise exception 'FLOVE:NOT_MEMBER';
  end if;
  return private.couple_next_day_start_at(couple, now());
end
$$;

revoke execute on function private.couple_day_at(uuid, timestamptz), private.couple_next_day_start_at(uuid, timestamptz) from public, anon, authenticated;
revoke execute on function public.couple_today(uuid), public.couple_next_day_start(uuid) from public, anon;
grant execute on function public.couple_today(uuid), public.couple_next_day_start(uuid) to authenticated;
