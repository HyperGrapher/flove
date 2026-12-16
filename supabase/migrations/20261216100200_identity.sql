-- Identity and couple tables (docs/design/02-backend.md section 4.1).

create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  display_name text not null check (char_length(display_name) between 1 and 40),
  avatar_path text,
  birthday date,
  locale text not null default 'en' check (locale in ('en', 'de')),
  timezone text not null default 'UTC',
  love_language text,
  relationship_type text,
  living_situation text,
  onboarding_step int not null default 0 check (onboarding_step >= 0),
  is_tester boolean not null default false,
  last_active_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table public.couples (
  id uuid primary key default gen_random_uuid(),
  timezone text not null default 'UTC',
  day_start int not null default 0 check (day_start between 0 and 1439),
  together_since date,
  status text not null default 'active' check (status in ('active', 'ended')),
  ended_at timestamptz,
  premium_source text not null default 'none' check (premium_source in ('none', 'test', 'play')),
  premium_until timestamptz,
  created_at timestamptz not null default now()
);

create table public.couple_members (
  couple_id uuid not null references public.couples (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  joined_at timestamptz not null default now(),
  left_at timestamptz,
  primary key (couple_id, user_id)
);
-- A user belongs to at most one active couple.
create unique index couple_members_one_active_per_user on public.couple_members (user_id) where left_at is null;
create index couple_members_couple_idx on public.couple_members (couple_id) where left_at is null;

create table public.pair_invites (
  code text primary key check (char_length(code) = 6),
  created_by uuid not null references public.profiles (id) on delete cascade,
  expires_at timestamptz not null default now() + interval '24 hours',
  used_by uuid references public.profiles (id) on delete set null,
  used_at timestamptz,
  created_at timestamptz not null default now()
);
create index pair_invites_created_by_idx on public.pair_invites (created_by);

create trigger profiles_set_updated_at before update on public.profiles
  for each row execute function extensions.moddatetime(updated_at);

alter table public.profiles enable row level security;
alter table public.couples enable row level security;
alter table public.couple_members enable row level security;
alter table public.pair_invites enable row level security;

-- Supabase grants new tables to the API roles by default; start from nothing and grant explicitly.
revoke all on public.profiles, public.couples, public.couple_members, public.pair_invites from anon, authenticated;
grant select on public.profiles, public.couples, public.couple_members, public.pair_invites to authenticated;
-- Column whitelist instead of "revoke update (is_tester)": is_tester, id and timestamps can never be written by the app.
grant update (display_name, avatar_path, birthday, locale, timezone, love_language, relationship_type,
              living_situation, onboarding_step, last_active_at) on public.profiles to authenticated;

-- Helper functions ----------------------------------------------------------------------------

create function private.my_couple_id() returns uuid
language sql stable security definer set search_path = ''
as $$
  select cm.couple_id
  from public.couple_members cm
  join public.couples c on c.id = cm.couple_id and c.status = 'active'
  where cm.user_id = auth.uid() and cm.left_at is null
  limit 1
$$;

create function private.partner_id(couple uuid) returns uuid
language sql stable security definer set search_path = ''
as $$
  select cm.user_id
  from public.couple_members cm
  where cm.couple_id = couple and cm.left_at is null and cm.user_id <> auth.uid()
  limit 1
$$;

create function private.is_member(couple uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.couple_members cm
    where cm.couple_id = couple and cm.user_id = auth.uid() and cm.left_at is null
  )
$$;

revoke execute on function private.my_couple_id(), private.partner_id(uuid), private.is_member(uuid) from public, anon;
grant execute on function private.my_couple_id(), private.partner_id(uuid), private.is_member(uuid) to authenticated;

-- Policies -------------------------------------------------------------------------------------

create policy profiles_select_self_or_partner on public.profiles for select to authenticated
  using (id = (select auth.uid()) or id = (select private.partner_id((select private.my_couple_id()))));

create policy profiles_update_self on public.profiles for update to authenticated
  using (id = (select auth.uid())) with check (id = (select auth.uid()));

create policy couples_select_member on public.couples for select to authenticated
  using (id = (select private.my_couple_id()));

create policy couple_members_select_member on public.couple_members for select to authenticated
  using (couple_id = (select private.my_couple_id()));

create policy pair_invites_select_creator on public.pair_invites for select to authenticated
  using (created_by = (select auth.uid()));

-- Profile row for every new account -------------------------------------------------------------

create function private.handle_new_user() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_name text;
  v_locale text;
begin
  v_name := nullif(btrim(coalesce(new.raw_user_meta_data ->> 'name', new.raw_user_meta_data ->> 'full_name', '')), '');
  if v_name is null then
    v_name := split_part(coalesce(new.email, ''), '@', 1);
  end if;
  if v_name is null or v_name = '' then
    v_name := 'Friend';
  end if;
  v_name := left(v_name, 40);
  v_locale := case when new.raw_user_meta_data ->> 'locale' in ('en', 'de') then new.raw_user_meta_data ->> 'locale' else 'en' end;
  insert into public.profiles (id, display_name, locale)
  values (new.id, v_name, v_locale);
  return new;
end
$$;
revoke execute on function private.handle_new_user() from public, anon, authenticated;

create trigger on_auth_user_created after insert on auth.users
  for each row execute function private.handle_new_user();
