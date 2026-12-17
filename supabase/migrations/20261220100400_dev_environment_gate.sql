-- Review 2026-12-17, M5: tester and dev functions work only where the server says it is a dev environment.
-- `private.require_tester()` now also needs the row ('environment', 'dev') in private.settings. A migration never
-- inserts that row: on flove-dev it is added once by hand in the SQL editor (docs/setup/before-you-start.md, section E),
-- locally it comes from seed.sql. The production project never gets it, so a tester flag alone grants nothing there.

create table private.settings (
  key text primary key,
  value text not null
);
alter table private.settings enable row level security;
revoke all on private.settings from public, anon, authenticated;

create or replace function private.require_tester() returns uuid
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
begin
  if v_me is null
     or not exists (select 1 from private.settings s where s.key = 'environment' and s.value = 'dev')
     or not exists (select 1 from public.profiles where id = v_me and is_tester) then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  return v_me;
end
$$;
revoke execute on function private.require_tester() from public, anon, authenticated;
