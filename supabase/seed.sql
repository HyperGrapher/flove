-- LOCAL ONLY (supabase db reset). Never applied to the hosted projects: `supabase db push` ignores it.
-- Test helpers for the pgTAP files in supabase/tests/database (docs/design/10-testing.md section 4).
create schema if not exists tests;
grant usage on schema tests to anon, authenticated;

create or replace function tests.create_user(p_email text, p_name text default null) returns uuid
language plpgsql set search_path = ''
as $$
declare
  v_id uuid := gen_random_uuid();
begin
  insert into auth.users (id, aud, role, email, raw_app_meta_data, raw_user_meta_data, created_at, updated_at)
  values (v_id, 'authenticated', 'authenticated', p_email, '{"provider":"email"}'::jsonb,
          case when p_name is null then '{}'::jsonb else jsonb_build_object('name', p_name) end, now(), now());
  return v_id;
end
$$;

create or replace function tests.authenticate_as(p_user uuid) returns void
language plpgsql set search_path = ''
as $$
begin
  perform set_config('request.jwt.claims', json_build_object('sub', p_user, 'role', 'authenticated')::text, true);
  perform set_config('request.jwt.claim.sub', p_user::text, true);
  set local role authenticated;
end
$$;

create or replace function tests.authenticate_anon() returns void
language plpgsql set search_path = ''
as $$
begin
  perform set_config('request.jwt.claims', '{"role":"anon"}', true);
  perform set_config('request.jwt.claim.sub', '', true);
  set local role anon;
end
$$;

create or replace function tests.clear_auth() returns void
language plpgsql set search_path = ''
as $$
begin
  reset role;
  perform set_config('request.jwt.claims', '', true);
  perform set_config('request.jwt.claim.sub', '', true);
end
$$;

create or replace function tests.make_couple(p_a uuid, p_b uuid,
                                              p_timezone text default 'UTC', p_day_start int default 0) returns uuid
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := gen_random_uuid();
begin
  insert into public.couples (id, timezone, day_start) values (v_couple, p_timezone, p_day_start);
  insert into public.couple_members (couple_id, user_id) values (v_couple, p_a), (v_couple, p_b);
  return v_couple;
end
$$;

grant execute on all functions in schema tests to anon, authenticated;

-- This is a dev environment: tester and bot functions work (migration 20261220100400). Hosted dev gets the same row by
-- hand; the production project never does.
insert into private.settings (key, value) values ('environment', 'dev') on conflict (key) do nothing;
