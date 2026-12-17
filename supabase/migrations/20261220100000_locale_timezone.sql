-- Review 2026-12-17, H1 + L5: the phone's language and time zone reach the server.
-- Before this, profiles.locale/timezone stayed at their defaults ('en', 'UTC'), so every couple's day rolled over at UTC
-- midnight and German users got English questions. Both columns (and onboarding_step, L5) are now written only
-- through validated functions, because an invalid time zone string would make every couple_day_at() call raise.

revoke update (locale, timezone, onboarding_step) on public.profiles from authenticated;

create function private.valid_timezone(p_timezone text) returns boolean
language sql stable set search_path = ''
as $$
  select p_timezone is not null and exists (select 1 from pg_catalog.pg_timezone_names n where n.name = p_timezone)
$$;
revoke execute on function private.valid_timezone(text) from public, anon, authenticated;

-- Called by the app after sign-in and on start whenever the phone's language or zone differs from the profile.
-- While the couple's zone is still the default 'UTC' it follows the caller (the first device to report wins);
-- later changes go through set_couple_timezone.
create function public.set_my_locale_and_timezone(locale text, timezone text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
begin
  if locale is null or locale not in ('en', 'de') then
    raise exception 'FLOVE:INVALID:locale';
  end if;
  if not private.valid_timezone(timezone) then
    raise exception 'FLOVE:INVALID:timezone';
  end if;
  update public.profiles p
    set locale = set_my_locale_and_timezone.locale, timezone = set_my_locale_and_timezone.timezone
    where p.id = v_me;
  if v_couple is not null then
    update public.couples c set timezone = set_my_locale_and_timezone.timezone
      where c.id = v_couple and c.timezone = 'UTC';
  end if;
end
$$;

-- Settings (M16) changes the couple's zone on purpose; either partner may do it.
create function public.set_couple_timezone(timezone text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid;
begin
  perform private.require_user();
  v_couple := private.my_couple_id();
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if not private.valid_timezone(timezone) then
    raise exception 'FLOVE:INVALID:timezone';
  end if;
  update public.couples c set timezone = set_couple_timezone.timezone where c.id = v_couple;
end
$$;

revoke execute on function public.set_my_locale_and_timezone(text, text), public.set_couple_timezone(text)
  from public, anon;
grant execute on function public.set_my_locale_and_timezone(text, text), public.set_couple_timezone(text)
  to authenticated;
