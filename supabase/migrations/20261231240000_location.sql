-- M20: location sharing and places (docs/design/06-location.md, docs/design/02-backend.md 4.11). Nothing is shared until both
-- of us said yes, neither has paused and the couple is premium; the row policy of live_locations holds that rule, so a wrong
-- app can't get around it. Only the latest position is kept, and it is deleted the moment sharing ends.

-- Settings of the app that can change without a new version ----------------------------------------------------------

create table public.app_config (
  key text primary key check (key ~ '^[a-z][a-z0-9_]{1,39}$'),
  value jsonb not null,
  updated_at timestamptz not null default now()
);
alter table public.app_config enable row level security;
create policy app_config_read on public.app_config for select to authenticated using (true);
revoke all on public.app_config from anon, authenticated;
grant select on public.app_config to authenticated;
-- Places need background location; if Google Play ever refuses that, they can be switched off alone (06-location.md §8).
insert into public.app_config (key, value) values ('places_enabled', 'true');

create function private.places_enabled() returns boolean
language sql stable security definer set search_path = ''
as $$ select coalesce((select c.value = 'true'::jsonb from public.app_config c where c.key = 'places_enabled'), true) $$;

-- Tables -------------------------------------------------------------------------------------------------------------

create table public.location_consent (
  couple_id uuid not null references public.couples (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  consented boolean not null default false,
  -- 'live': my position while my app is open; 'on_my_way': only during a trip
  mode text not null default 'live' check (mode in ('live', 'on_my_way')),
  paused boolean not null default false,
  -- when I said yes, or last reminded my partner of it
  asked_at timestamptz,
  trip_started_at timestamptz,
  trip_until timestamptz,
  updated_at timestamptz not null default now(),
  primary key (couple_id, user_id)
);

create table public.live_locations (
  user_id uuid primary key references public.profiles (id) on delete cascade,
  couple_id uuid not null references public.couples (id) on delete cascade,
  lat double precision not null check (lat between -90 and 90),
  lng double precision not null check (lng between -180 and 180),
  accuracy_m real not null check (accuracy_m >= 0),
  battery int check (battery between 0 and 100),
  updated_at timestamptz not null default now(),
  expires_at timestamptz not null
);
create index live_locations_couple on public.live_locations (couple_id);

create table public.places (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  created_by uuid references public.profiles (id) on delete set null,
  name text not null check (char_length(name) between 1 and 40),
  icon text not null default 'pin' check (icon in ('home', 'work', 'study', 'gym', 'food', 'heart', 'pin')),
  lat double precision not null check (lat between -90 and 90),
  lng double precision not null check (lng between -180 and 180),
  radius_m int not null check (radius_m between 100 and 1000),
  -- whose arrivals it reports; null is both of us
  for_user uuid references public.profiles (id) on delete cascade,
  active boolean not null default true,
  created_at timestamptz not null default now()
);
create index places_couple on public.places (couple_id);

create table public.place_events (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  place_id uuid not null references public.places (id) on delete cascade,
  kind text not null check (kind in ('arrive', 'leave')),
  created_at timestamptz not null default now()
);
create index place_events_latest on public.place_events (couple_id, user_id, created_at desc);
create index place_events_place on public.place_events (place_id);

-- Rules --------------------------------------------------------------------------------------------------------------

-- Both said yes, nobody has paused, and it is paid for. Everything about location asks this one function.
create function private.location_active(p_couple uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select private.is_member(p_couple) and public.is_premium(p_couple) and (
    select count(*) = 2
    from public.couple_members m
    join public.location_consent c on c.couple_id = m.couple_id and c.user_id = m.user_id
    where m.couple_id = p_couple and m.left_at is null and c.consented and not c.paused)
$$;

alter table public.location_consent enable row level security;
alter table public.live_locations enable row level security;
alter table public.places enable row level security;
alter table public.place_events enable row level security;

create policy location_consent_members on public.location_consent for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy live_locations_mine on public.live_locations for select to authenticated
  using (user_id = (select auth.uid()));
create policy live_locations_partner on public.live_locations for select to authenticated
  using (couple_id = (select private.my_couple_id()) and expires_at > now() and (select private.location_active(couple_id)));
create policy places_members on public.places for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy place_events_members on public.place_events for select to authenticated
  using (couple_id = (select private.my_couple_id()));

revoke all on public.location_consent, public.live_locations, public.places, public.place_events from anon, authenticated;
grant select on public.location_consent, public.live_locations, public.places, public.place_events to authenticated;

alter publication supabase_realtime add table public.live_locations;
alter publication supabase_realtime add table public.location_consent;

-- What ends sharing also deletes ---------------------------------------------------------------------------------------

create function private.location_consent_closed() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  if not new.consented or new.paused then
    new.trip_started_at := null;
    new.trip_until := null;
    delete from public.live_locations l where l.user_id = new.user_id;
  end if;
  new.updated_at := now();
  return new;
end
$$;
create trigger location_consent_closed before insert or update on public.location_consent
  for each row execute function private.location_consent_closed();

create function private.forget_positions(p_couple uuid) returns void
language sql security definer set search_path = ''
as $$
  delete from public.live_locations where couple_id = p_couple;
  update public.location_consent set trip_started_at = null, trip_until = null
  where couple_id = p_couple and trip_until is not null;
$$;

create function private.location_premium_lost() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  if not (new.premium_source = 'test' or (new.premium_source = 'play' and coalesce(new.premium_until > now(), false))) then
    perform private.forget_positions(new.id);
  end if;
  return new;
end
$$;
create trigger couples_location_premium after update of premium_source, premium_until on public.couples
  for each row execute function private.location_premium_lost();

-- After an unpair nothing about where we are is left.
create function private.location_unpaired() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  delete from public.live_locations where couple_id = new.couple_id;
  delete from public.location_consent where couple_id = new.couple_id;
  delete from public.places where couple_id = new.couple_id;
  return new;
end
$$;
create trigger couple_members_location after update of left_at on public.couple_members
  for each row when (old.left_at is null and new.left_at is not null) execute function private.location_unpaired();

-- Every 15 minutes: what expired, what premium no longer covers (a Play subscription ends without an update), old events.
create function private.location_cleanup() returns void
language plpgsql security definer set search_path = ''
as $$
begin
  delete from public.live_locations l using public.couples c
  where c.id = l.couple_id and (l.expires_at <= now()
    or not (c.premium_source = 'test' or (c.premium_source = 'play' and coalesce(c.premium_until > now(), false))));
  update public.location_consent set trip_started_at = null, trip_until = null where trip_until <= now();
  delete from public.place_events where created_at < now() - interval '30 days';
end
$$;
select cron.schedule('location-cleanup', '*/15 * * * *', $$select private.location_cleanup()$$);

-- Reading ------------------------------------------------------------------------------------------------------------

-- One side of the picture. The position comes through the row policies: this function runs as the caller.
create function private.location_side(p_couple uuid, p_user uuid) returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object(
    'consented', coalesce(c.consented, false), 'mode', coalesce(c.mode, 'live'), 'paused', coalesce(c.paused, false),
    'asked_at', case when c.consented then c.asked_at end,
    'trip_started_at', case when c.trip_until > now() then c.trip_started_at end,
    'trip_until', case when c.trip_until > now() then c.trip_until end,
    'position', (
      select jsonb_build_object('lat', l.lat, 'lng', l.lng, 'accuracy_m', l.accuracy_m, 'battery', l.battery, 'updated_at', l.updated_at)
      from public.live_locations l where l.user_id = p_user and l.expires_at > now()),
    -- where I last arrived and have not left
    'at_place', (
      select case when e.kind = 'arrive' then jsonb_build_object('id', e.place_id, 'since', e.created_at) end
      from public.place_events e where e.couple_id = p_couple and e.user_id = p_user
      order by e.created_at desc limit 1))
  from (select 1) one
  left join public.location_consent c on c.couple_id = p_couple and c.user_id = p_user
$$;

create function private.place_json(p_place public.places) returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object('id', p_place.id, 'name', p_place.name, 'icon', p_place.icon, 'lat', p_place.lat, 'lng', p_place.lng,
    'radius_m', p_place.radius_m, 'active', p_place.active,
    'who', case when p_place.for_user is null then 'both' when p_place.for_user = auth.uid() then 'me' else 'partner' end)
$$;

create function public.location_state() returns jsonb
language plpgsql stable security invoker set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_mine public.location_consent;
  v_theirs public.location_consent;
  v_active boolean;
  v_partner_side jsonb;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select m.user_id into v_partner from public.couple_members m
  where m.couple_id = v_couple and m.left_at is null and m.user_id <> v_me;
  select * into v_mine from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me;
  select * into v_theirs from public.location_consent c where c.couple_id = v_couple and c.user_id = v_partner;
  v_active := private.location_active(v_couple);
  v_partner_side := private.location_side(v_couple, v_partner);
  if not v_active then
    v_partner_side := v_partner_side || '{"at_place": null}'::jsonb;
  end if;
  return jsonb_build_object(
    'active', v_active,
    'places_enabled', private.places_enabled(),
    -- my partner asked, and I have said neither yes nor no since
    'asked', coalesce(v_theirs.consented, false) and not coalesce(v_mine.consented, false)
      and coalesce(v_mine.updated_at < v_theirs.asked_at, true),
    'me', private.location_side(v_couple, v_me),
    'partner', v_partner_side,
    'places', coalesce((select jsonb_agg(private.place_json(p) order by p.created_at, p.id)
                        from public.places p where p.couple_id = v_couple), '[]'::jsonb));
end
$$;

-- Consent ------------------------------------------------------------------------------------------------------------

create function private.location_couple(p_premium boolean) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
begin
  perform private.require_user();
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_premium and not public.is_premium(v_couple) then
    raise exception 'FLOVE:PREMIUM_REQUIRED';
  end if;
  -- one change of a couple's location settings at a time
  perform 1 from public.couples c where c.id = v_couple for update;
  return v_couple;
end
$$;

-- Yes needs premium; no always works. "No" to a question that was never answered only closes the question.
create function public.set_location_consent(p_consented boolean, p_mode text default null) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(coalesce(p_consented, false));
  v_old public.location_consent;
  v_both boolean;
begin
  if p_consented is null then
    raise exception 'FLOVE:INVALID:consented';
  end if;
  if p_mode is not null and p_mode not in ('live', 'on_my_way') then
    raise exception 'FLOVE:INVALID:mode';
  end if;
  select * into v_old from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me;
  insert into public.location_consent as c (couple_id, user_id, consented, mode, asked_at)
  values (v_couple, v_me, p_consented, coalesce(p_mode, 'live'), case when p_consented then now() end)
  on conflict (couple_id, user_id) do update set
    consented = excluded.consented, mode = coalesce(p_mode, c.mode),
    -- a new yes starts fresh; it never stays paused from last time
    paused = c.paused and c.consented and excluded.consented,
    asked_at = case when excluded.consented and c.consented then c.asked_at else excluded.asked_at end;
  -- outside a trip, "only on my way" has no position to show
  if p_mode = 'on_my_way' then
    delete from public.live_locations l using public.location_consent c
    where l.user_id = v_me and c.couple_id = v_couple and c.user_id = v_me and c.trip_until is null;
  end if;
  if coalesce(v_old.consented, false) <> p_consented then
    select exists (select 1 from public.location_consent c
                   where c.couple_id = v_couple and c.user_id <> v_me and c.consented) into v_both;
    perform private.emit(v_couple, v_me, 'location_consent_changed', null, null,
      jsonb_build_object('on', p_consented, 'both', p_consented and v_both));
  elsif p_mode is not null and p_mode is distinct from v_old.mode and v_old.consented then
    perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  end if;
  return public.location_state();
end
$$;

-- Asks again, at most twice a day.
create function public.ask_location_consent() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_mine public.location_consent;
begin
  select * into v_mine from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me;
  if not coalesce(v_mine.consented, false)
     or exists (select 1 from public.location_consent c where c.couple_id = v_couple and c.user_id <> v_me and c.consented) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  if v_mine.asked_at > now() - interval '12 hours' then
    raise exception 'FLOVE:LIMIT_REACHED:ask_pace';
  end if;
  update public.location_consent set asked_at = now() where couple_id = v_couple and user_id = v_me;
  perform private.emit(v_couple, v_me, 'location_consent_changed', null, null, '{"on": true, "both": false}'::jsonb);
end
$$;

-- Paused is all the other phone ever learns: a silent row, no push that shows, no reason.
create function public.pause_location(p_paused boolean) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(false);
begin
  update public.location_consent c set paused = p_paused
  where c.couple_id = v_couple and c.user_id = v_me and c.consented and c.paused <> p_paused;
  if found then
    perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  elsif not exists (select 1 from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me and c.consented) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  return public.location_state();
end
$$;

-- Positions ----------------------------------------------------------------------------------------------------------

-- False when nothing was stored because sharing is not on (any more): the phone stops. A live position lasts a day at most,
-- a trip's until the trip ends, whatever the phone asks for.
create function public.report_location(
  p_lat double precision, p_lng double precision, p_accuracy real, p_battery int default null, p_expires_at timestamptz default null
) returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_mine public.location_consent;
  v_until timestamptz;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_lat is null or p_lng is null or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
    raise exception 'FLOVE:INVALID:position';
  end if;
  -- shared lock: a pause or a stop that runs now is either before this report or deletes what it wrote
  select * into v_mine from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me for share;
  if not private.location_active(v_couple) then
    return false;
  end if;
  if v_mine.trip_until > now() then
    v_until := v_mine.trip_until;
  elsif v_mine.mode = 'live' then
    v_until := now() + interval '24 hours';
  else
    return false;
  end if;
  insert into public.live_locations as l (user_id, couple_id, lat, lng, accuracy_m, battery, updated_at, expires_at)
  values (v_me, v_couple, p_lat, p_lng, greatest(coalesce(p_accuracy, 0), 0),
          case when p_battery between 0 and 100 then p_battery end, now(), least(v_until, greatest(coalesce(p_expires_at, v_until), now() + interval '1 minute')))
  on conflict (user_id) do update set couple_id = excluded.couple_id, lat = excluded.lat, lng = excluded.lng,
    accuracy_m = excluded.accuracy_m, battery = excluded.battery, updated_at = excluded.updated_at, expires_at = excluded.expires_at;
  return true;
end
$$;

-- A trip of at most two hours; starting again starts the two hours again. Returns when it ends.
create function public.start_on_my_way() returns timestamptz
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_until timestamptz := now() + interval '2 hours';
begin
  if not private.location_active(v_couple) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  update public.location_consent set trip_started_at = now(), trip_until = v_until where couple_id = v_couple and user_id = v_me;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  return v_until;
end
$$;

create function public.stop_on_my_way() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(false);
  v_mode text;
begin
  update public.location_consent c set trip_started_at = null, trip_until = null
  where c.couple_id = v_couple and c.user_id = v_me and c.trip_until is not null
  returning c.mode into v_mode;
  if not found then
    return;
  end if;
  if v_mode = 'on_my_way' then
    delete from public.live_locations where user_id = v_me;
  else
    update public.live_locations set expires_at = updated_at + interval '24 hours' where user_id = v_me;
  end if;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
end
$$;

-- Places -------------------------------------------------------------------------------------------------------------

create function private.check_place(p_name text, p_icon text, p_lat double precision, p_lng double precision, p_radius_m int, p_who text)
returns text
language plpgsql immutable set search_path = ''
as $$
declare
  v_name text := btrim(coalesce(p_name, ''));
begin
  if char_length(v_name) not between 1 and 40 then
    raise exception 'FLOVE:INVALID:name';
  end if;
  if p_icon is null or p_icon not in ('home', 'work', 'study', 'gym', 'food', 'heart', 'pin') then
    raise exception 'FLOVE:INVALID:icon';
  end if;
  if p_lat is null or p_lng is null or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
    raise exception 'FLOVE:INVALID:position';
  end if;
  if p_radius_m is null or p_radius_m not between 100 and 1000 then
    raise exception 'FLOVE:INVALID:radius';
  end if;
  if p_who is null or p_who not in ('both', 'me', 'partner') then
    raise exception 'FLOVE:INVALID:who';
  end if;
  return v_name;
end
$$;

create function private.place_person(p_couple uuid, p_who text) returns uuid
language sql stable security definer set search_path = ''
as $$ select case p_who when 'me' then auth.uid() when 'partner' then private.partner_id(p_couple) end $$;

create function public.create_place(
  p_name text, p_lat double precision, p_lng double precision, p_radius_m int default 200, p_who text default 'both', p_icon text default 'pin'
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_name text := private.check_place(p_name, p_icon, p_lat, p_lng, p_radius_m, p_who);
  v_id uuid;
begin
  if not private.places_enabled() then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if (select count(*) from public.places p where p.couple_id = v_couple) >= 5 then
    raise exception 'FLOVE:LIMIT_REACHED:places';
  end if;
  insert into public.places (couple_id, created_by, name, icon, lat, lng, radius_m, for_user)
  values (v_couple, v_me, v_name, p_icon, p_lat, p_lng, p_radius_m, private.place_person(v_couple, p_who))
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  return v_id;
end
$$;

-- Either of us may change, switch off or delete any place: it may be about the one who did not make it.
create function public.update_place(
  p_place uuid, p_name text, p_lat double precision, p_lng double precision, p_radius_m int, p_who text, p_icon text, p_active boolean default true
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_name text := private.check_place(p_name, p_icon, p_lat, p_lng, p_radius_m, p_who);
begin
  -- somewhere else now, so "is at" no longer holds
  delete from public.place_events e using public.places p
  where p.id = p_place and p.couple_id = v_couple and e.place_id = p.id and (p.lat <> p_lat or p.lng <> p_lng);
  update public.places p
  set name = v_name, icon = p_icon, lat = p_lat, lng = p_lng, radius_m = p_radius_m, active = coalesce(p_active, true),
      for_user = private.place_person(v_couple, p_who)
  where p.id = p_place and p.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
end
$$;

create function public.delete_place(p_place uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(false);
begin
  delete from public.places p where p.id = p_place and p.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
end
$$;

-- From a phone's geofence, maybe later when it was offline. False when there is nothing new to tell: the same thing twice, a
-- place that is off, or news older than six hours.
create function public.report_place_event(p_place uuid, p_kind text, p_at timestamptz default null) returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_place public.places;
  v_last public.place_events;
  v_at timestamptz := least(coalesce(p_at, now()), now());
begin
  if p_kind is null or p_kind not in ('arrive', 'leave') then
    raise exception 'FLOVE:INVALID:kind';
  end if;
  if not private.places_enabled() or not private.location_active(v_couple) then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  select * into v_place from public.places p where p.id = p_place and p.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_place.for_user is not null and v_place.for_user <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  select * into v_last from public.place_events e where e.user_id = v_me and e.place_id = p_place order by e.created_at desc limit 1;
  if not v_place.active or v_at < now() - interval '6 hours' or v_last.kind = p_kind or v_last.created_at >= v_at then
    return false;
  end if;
  insert into public.place_events (couple_id, user_id, place_id, kind, created_at) values (v_couple, v_me, p_place, p_kind, v_at);
  perform private.emit(v_couple, v_me, case p_kind when 'arrive' then 'place_arrive' else 'place_leave' end, 'place', p_place,
    jsonb_build_object('title', v_place.name, 'icon', v_place.icon));
  return true;
end
$$;

-- Memories on the map --------------------------------------------------------------------------------------------------
-- The functions of M11 with a position (both or neither). Old app versions call them without one.
create function private.set_memory_position(p_memory uuid, p_lat double precision, p_lng double precision) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  if (p_lat is null) <> (p_lng is null) or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
    raise exception 'FLOVE:INVALID:position';
  end if;
  update public.memories set lat = p_lat, lng = p_lng where id = p_memory;
end
$$;

alter function public.create_memory(text, date, text, text) set schema private;
alter function public.update_memory(uuid, text, date, text) set schema private;
alter function public.list_memories() set schema private;

create function public.create_memory(
  p_title text, p_happened_on date default null, p_place_name text default null, p_side_body text default null,
  p_lat double precision default null, p_lng double precision default null
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid := private.create_memory(p_title, p_happened_on, p_place_name, p_side_body);
begin
  perform private.set_memory_position(v_id, p_lat, p_lng);
  return v_id;
end
$$;

create function public.update_memory(
  p_memory uuid, p_title text, p_happened_on date, p_place_name text,
  p_lat double precision default null, p_lng double precision default null
) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.update_memory(p_memory, p_title, p_happened_on, p_place_name);
  perform private.set_memory_position(p_memory, p_lat, p_lng);
end
$$;

create function public.list_memories() returns jsonb
language sql stable set search_path = ''
as $$
  select coalesce(jsonb_agg(x.memory || jsonb_build_object('lat', m.lat, 'lng', m.lng) order by x.n), '[]'::jsonb)
  from jsonb_array_elements(private.list_memories()) with ordinality as x(memory, n)
  left join public.memories m on m.id = (x.memory ->> 'id')::uuid
$$;

-- Export: what M17's file did not know yet. Still as the caller, behind the same row policies. Those hide a couple that
-- ended, so the spots of my own memories there are read like `private.export_earlier` does it (D-286).
create function private.export_earlier_memory_places() returns jsonb
language sql stable security definer set search_path = ''
as $$
  select coalesce(jsonb_agg(jsonb_build_object('title', m.title, 'day', m.happened_on, 'lat', m.lat, 'lng', m.lng)
    order by m.happened_on, m.created_at), '[]'::jsonb)
  from public.couple_members me
  join public.memories m on m.couple_id = me.couple_id and m.created_by = me.user_id
  where me.user_id = auth.uid() and me.left_at is not null and m.lat is not null
$$;
alter function public.export_my_data() set schema private;
create function public.export_my_data() returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select private.export_my_data() || jsonb_build_object(
    'location', (
      select jsonb_build_object('sharing', c.consented, 'mode', c.mode, 'paused', c.paused, 'position', (
        select jsonb_build_object('lat', l.lat, 'lng', l.lng, 'at', l.updated_at) from public.live_locations l where l.user_id = c.user_id))
      from public.location_consent c where c.user_id = auth.uid()),
    'places', coalesce((select jsonb_agg(private.place_json(p) - 'id' order by p.created_at) from public.places p), '[]'::jsonb),
    'my_place_events', coalesce((
      select jsonb_agg(jsonb_build_object('place', p.name, 'kind', e.kind, 'at', e.created_at) order by e.created_at)
      from public.place_events e join public.places p on p.id = e.place_id where e.user_id = auth.uid()), '[]'::jsonb),
    'memory_places', coalesce((
      select jsonb_agg(jsonb_build_object('title', m.title, 'day', m.happened_on, 'lat', m.lat, 'lng', m.lng) order by m.happened_on)
      from public.memories m where m.lat is not null), '[]'::jsonb),
    'earlier_memory_places', private.export_earlier_memory_places())
$$;

-- Push ---------------------------------------------------------------------------------------------------------------

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter',
                         'event', 'round', 'checkin', 'dates', 'location', 'map'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('location_consent_changed', 'notif_location_asked_title', 'notif_location_asked_body', 'location', false),
  ('place_arrive', 'notif_place_arrive_title', 'notif_place_arrive_body', 'map', false),
  ('place_leave', 'notif_place_leave_title', 'notif_place_leave_body', 'map', false),
  -- never shown: it wakes the other phone, whose places and trip depend on it
  ('location_changed', 'notif_location_changed_title', 'notif_location_changed_body', 'location', false);

create or replace function private.enqueue_push() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_push private.push_types;
  v_recipient uuid;
  v_actor_name text;
  v_pref boolean;
  v_status text;
  v_key text;
  v_link text;
  v_collapse text;
  v_args jsonb;
  v_body_key text;
  v_title_key text;
  v_just_me boolean;
  v_id uuid;
begin
  select pt.* into v_push from private.push_types pt where pt.type = new.type;
  if not found then
    return new;
  end if;

  select p.display_name into v_actor_name from public.profiles p where p.id = new.actor_id;
  v_link := case
    when new.type = 'thread_message' then
      case when new.subject_type = 'question' and new.subject_id is not null
        then 'flove://open/question/' || new.subject_id::text
        when new.subject_type = 'letter' and new.subject_id is not null
        then 'flove://open/letter/' || new.subject_id::text
        when new.subject_type = 'game' and new.payload ? 'round_id'
        then 'flove://open/round/' || (new.payload ->> 'round_id') || '/' || new.subject_id::text
        when new.subject_type = 'checkin' and new.payload ? 'checkin_id'
        then 'flove://open/checkin/' || (new.payload ->> 'checkin_id') || '/' || new.subject_id::text
        else 'flove://open/home' end
    else 'flove://open/' || v_push.open_target
      || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end
  end;
  v_collapse := case
    when new.type = 'thread_message' and new.subject_id is not null then 'thread:' || new.subject_id::text
    -- "ready to reveal" replaces "your turn" of the same round
    when new.type in ('game_turn', 'game_finished', 'game_nudge') then 'game:' || new.subject_id::text
    when new.type = 'date_idea_match' then 'date:' || new.subject_id::text
    -- "left Home" replaces "arrived at Home"
    when new.type in ('place_arrive', 'place_leave') then 'place:' || new.subject_id::text
    else new.type end;
  v_args := case when new.actor_id is null then '{}'::jsonb
                 else jsonb_build_object('name', coalesce(v_actor_name, '')) end;
  if new.type = 'mood_set' and new.payload ? 'mood' then
    v_args := v_args || jsonb_build_object('mood', new.payload ->> 'mood');
  end if;
  -- M2 (review M11): the ask names the memory ("Ada would love to read your side of 'Kaş'").
  if new.type = 'memory_side_asked' and new.payload ? 'title' then
    v_args := v_args || jsonb_build_object('title', new.payload ->> 'title');
  end if;
  -- M13: the event's title, for "Deniz planned Dinner"
  if new.type in ('event_created', 'event_updated') and new.payload ? 'title' then
    v_args := v_args || jsonb_build_object('title', new.payload ->> 'title');
  end if;
  -- M14: the deck's title and the type, for "Little Things is ready to reveal"
  if new.type in ('game_turn', 'game_finished', 'game_nudge') then
    v_args := v_args || jsonb_build_object('title', coalesce(new.payload ->> 'title', ''), 'type', coalesce(new.payload ->> 'type', ''));
  end if;
  -- M16: the idea's title, for "You both want: Pottery class"; M20: the place's name
  if new.type in ('date_idea_match', 'place_arrive', 'place_leave') then
    v_args := v_args || jsonb_build_object('title', coalesce(new.payload ->> 'title', ''));
  end if;
  -- M3 (review M13): a moved event whose answer was taken back asks for a new one
  v_body_key := case when new.type = 'event_updated' and new.payload ? 'reanswer'
    then 'notif_event_updated_reanswer_body'
    -- M16: the second of us to finish the check-in opens it
    when new.type = 'checkin_done' and new.payload ->> 'both' = 'true' then 'notif_checkin_open_body'
    else v_push.body_key end;

  -- A "Just me" event (D-206): only its creator attends, and the partner still hears that it was added.
  v_just_me := new.type in ('event_created', 'event_updated')
    and exists (select 1 from public.events ev where ev.id = new.subject_id and ev.who = 'me');

  for v_recipient in
    select cm.user_id
    from public.couple_members cm
    where cm.couple_id = new.couple_id and cm.left_at is null and cm.user_id is distinct from new.actor_id
      -- M13: a changed event is pushed only to the people it is for; a new one also tells the partner of a
      -- "Just me" event (D-181, D-206)
      and (new.type <> 'event_updated' or private.is_event_attendee(new.subject_id, cm.user_id))
  loop
    v_key := case new.type
      when 'question_answered' then 'question_answered:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      when 'new_day' then 'new_day:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      else new.type || ':' || new.id::text || ':' || v_recipient::text
    end;

    select (n.types ->> new.type)::boolean into v_pref
    from public.notification_prefs n where n.user_id = v_recipient;
    v_status := case when coalesce(v_pref, true) then 'pending' else 'skipped' end;

    v_title_key := v_push.title_key;
    -- M20: the second yes starts the sharing
    if new.type = 'location_consent_changed' and new.payload ->> 'both' = 'true' then
      v_title_key := 'notif_location_on_title';
      v_body_key := 'notif_location_on_body';
    end if;
    if new.type = 'event_created' and v_just_me and not private.is_event_attendee(new.subject_id, v_recipient) then
      v_title_key := 'notif_event_added_title';
    end if;

    insert into public.notification_outbox (
      user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
      silent, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, new.type, v_title_key, v_body_key, v_args,
      v_link, v_collapse, private.quiet_now(v_recipient, now())
        -- M20: a pause, a stop and a changed place only wake the phone; nobody is told off by a notification
        or new.type = 'location_changed' or (new.type = 'location_consent_changed' and new.payload ->> 'on' = 'false'), v_key, v_status, now()
    )
    on conflict (dedupe_key) do nothing
    returning id into v_id;

    if v_id is not null and v_status = 'pending' then
      perform private.post_push(v_id);
    end if;
  end loop;
  return new;
end
$$;

-- Grants -------------------------------------------------------------------------------------------------------------

revoke execute on function
  private.location_consent_closed(), private.forget_positions(uuid), private.location_premium_lost(), private.location_unpaired(),
  private.location_cleanup(), private.location_couple(boolean), private.place_person(uuid, text),
  private.check_place(text, text, double precision, double precision, int, text),
  private.set_memory_position(uuid, double precision, double precision),
  private.create_memory(text, date, text, text), private.update_memory(uuid, text, date, text)
  from public, anon, authenticated;
revoke execute on function
  private.places_enabled(), private.location_active(uuid), private.location_side(uuid, uuid), private.place_json(public.places),
  private.list_memories(), private.export_my_data(), private.export_earlier_memory_places()
  from public, anon;
grant execute on function
  private.places_enabled(), private.location_active(uuid), private.location_side(uuid, uuid), private.place_json(public.places),
  private.list_memories(), private.export_my_data(), private.export_earlier_memory_places()
  to authenticated;

revoke execute on function
  public.location_state(), public.set_location_consent(boolean, text), public.ask_location_consent(), public.pause_location(boolean),
  public.report_location(double precision, double precision, real, int, timestamptz), public.start_on_my_way(), public.stop_on_my_way(),
  public.create_place(text, double precision, double precision, int, text, text),
  public.update_place(uuid, text, double precision, double precision, int, text, text, boolean), public.delete_place(uuid),
  public.report_place_event(uuid, text, timestamptz),
  public.create_memory(text, date, text, text, double precision, double precision),
  public.update_memory(uuid, text, date, text, double precision, double precision), public.list_memories(), public.export_my_data()
  from public, anon;
grant execute on function
  public.location_state(), public.set_location_consent(boolean, text), public.ask_location_consent(), public.pause_location(boolean),
  public.report_location(double precision, double precision, real, int, timestamptz), public.start_on_my_way(), public.stop_on_my_way(),
  public.create_place(text, double precision, double precision, int, text, text),
  public.update_place(uuid, text, double precision, double precision, int, text, text, boolean), public.delete_place(uuid),
  public.report_place_event(uuid, text, timestamptz),
  public.create_memory(text, date, text, text, double precision, double precision),
  public.update_memory(uuid, text, date, text, double precision, double precision), public.list_memories(), public.export_my_data()
  to authenticated;
