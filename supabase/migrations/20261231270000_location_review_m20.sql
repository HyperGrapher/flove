-- Review M20 2026-12-24 (docs/reviews/review-M20-2026-12-24.md): how old a position may be for "together" (H2), arrivals that
-- were never left (M2), a place that is only renamed (M6), who may call what (L2) and a pace for "is on the way" (L12).
-- Decisions D-331 to D-335.

-- M2: arrivals that nobody can end any more --------------------------------------------------------------------------

-- While one of us pauses, says no or premium is over, the phones notice nothing. An arrival from before then counts no longer:
-- the partner is not "at Work" for weeks, and the next arrival is news. The events stay, for the export.
alter table public.location_consent add column places_closed_at timestamptz;
-- the same for one place that was switched off
alter table public.places add column closed_at timestamptz;

-- The circles go from both phones when one of us stops, so the later of the two counts.
create function private.places_closed_at(p_couple uuid) returns timestamptz
language sql stable security definer set search_path = ''
as $$ select coalesce(max(c.places_closed_at), '-infinity') from public.location_consent c where c.couple_id = p_couple $$;

create or replace function private.location_consent_closed() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  if not new.consented or new.paused then
    new.trip_until := null;
    delete from public.live_locations l where l.user_id = new.user_id;
    if tg_op = 'UPDATE' and old.consented and not old.paused then
      new.places_closed_at := now();
    end if;
  end if;
  if new.trip_until is null then
    new.trip_started_at := null;
    new.trip_near := null;
    new.mode := coalesce(new.mode_after, new.mode);
    new.mode_after := null;
  end if;
  new.updated_at := now();
  return new;
end
$$;

create or replace function private.forget_positions(p_couple uuid) returns void
language sql security definer set search_path = ''
as $$
  delete from public.live_locations where couple_id = p_couple;
  update public.location_consent set trip_started_at = null, trip_until = null, places_closed_at = now()
  where couple_id = p_couple and consented;
$$;

create or replace function private.location_cleanup() returns void
language plpgsql security definer set search_path = ''
as $$
begin
  delete from public.live_locations l using public.couples c
  where c.id = l.couple_id and (l.expires_at <= now()
    or not (c.premium_source = 'test' or (c.premium_source = 'play' and coalesce(c.premium_until > now(), false))));
  update public.location_consent set trip_started_at = null, trip_until = null where trip_until <= now();
  -- a Play subscription ends without an update of the couple
  update public.location_consent l set places_closed_at = now()
  from public.couples c
  where c.id = l.couple_id and l.consented
    and not (c.premium_source = 'test' or (c.premium_source = 'play' and coalesce(c.premium_until > now(), false)))
    and exists (select 1 from public.place_events e
                where e.couple_id = l.couple_id and e.created_at > private.places_closed_at(l.couple_id));
  delete from public.place_events where created_at < now() - interval '30 days';
end
$$;

create or replace function private.location_side(p_couple uuid, p_user uuid) returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object(
    'consented', coalesce(c.consented, false), 'mode', coalesce(private.share_mode(c), 'live'),
    -- what a running trip goes back to; null when I share only on the way
    'mode_after', case when c.trip_until > now() then c.mode_after end, 'paused', coalesce(c.paused, false),
    'asked_at', case when c.consented then c.asked_at end,
    'trip_started_at', case when c.trip_until > now() then c.trip_started_at end,
    'trip_until', case when c.trip_until > now() then c.trip_until end,
    'position', (
      select jsonb_build_object('lat', l.lat, 'lng', l.lng, 'accuracy_m', l.accuracy_m, 'battery', l.battery, 'updated_at', l.updated_at)
      from public.live_locations l where l.user_id = p_user and l.expires_at > now()),
    -- which of the reader's own places they last arrived at and have not left; the one it is about never sees it
    'at_place', (
      select case when e.kind = 'arrive' and e.created_at > greatest(private.places_closed_at(p_couple), p.closed_at)
        then jsonb_build_object('id', e.place_id, 'since', e.created_at) end
      from public.place_events e join public.places p on p.id = e.place_id
      where e.couple_id = p_couple and e.user_id = p_user and p.created_by = auth.uid()
      order by e.created_at desc limit 1))
  from (select 1) one
  left join public.location_consent c on c.couple_id = p_couple and c.user_id = p_user
$$;

create or replace function public.report_place_event(p_place uuid, p_kind text, p_at timestamptz default null) returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_place public.places;
  v_last public.place_events;
  v_at timestamptz := least(coalesce(p_at, now()), now());
  v_closed timestamptz;
begin
  if p_kind is null or p_kind not in ('arrive', 'leave') then
    raise exception 'FLOVE:INVALID:kind';
  end if;
  if not private.places_enabled() or not private.location_active(v_couple) then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  select * into v_place from public.places p where p.id = p_place and p.couple_id = v_couple and p.for_user = v_me;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  v_closed := greatest(private.places_closed_at(v_couple), v_place.closed_at);
  select * into v_last from public.place_events e where e.user_id = v_me and e.place_id = p_place order by e.created_at desc limit 1;
  if not v_place.active or v_at < now() - interval '6 hours' or v_at < v_closed or v_last.created_at >= v_at
    or (v_last.kind = p_kind and v_last.created_at > v_closed) then
    return false;
  end if;
  insert into public.place_events (couple_id, user_id, place_id, kind, created_at) values (v_couple, v_me, p_place, p_kind, v_at);
  -- written at once with its reader, so the row never shows up on the phone it is about
  insert into public.feed_events (couple_id, actor_id, type, subject_type, subject_id, day, payload, only_for)
  values (v_couple, v_me, case p_kind when 'arrive' then 'place_arrive' else 'place_leave' end, 'place', p_place,
    private.couple_day_at(v_couple, now()), jsonb_build_object('title', v_place.name, 'icon', v_place.icon), v_place.created_by);
  return true;
end
$$;

-- M6: a new name is not a new spot -----------------------------------------------------------------------------------

create function private.metres(p_lat_a double precision, p_lng_a double precision, p_lat_b double precision, p_lng_b double precision)
returns double precision
language sql immutable set search_path = ''
as $$
  select 2 * 6371000 * asin(least(1, sqrt(
    sin(radians(p_lat_b - p_lat_a) / 2) ^ 2
    + cos(radians(p_lat_a)) * cos(radians(p_lat_b)) * sin(radians(p_lng_b - p_lng_a) / 2) ^ 2)))
$$;
create or replace function private.location_gap(p_a public.live_locations, p_b public.live_locations) returns double precision
language sql immutable set search_path = ''
as $$ select private.metres(p_a.lat, p_a.lng, p_b.lat, p_b.lng) $$;

create or replace function public.update_place(
  p_place uuid, p_name text, p_lat double precision, p_lng double precision, p_radius_m int, p_icon text, p_active boolean default true
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_name text := private.check_place(p_name, p_icon, p_lat, p_lng, p_radius_m);
  v_old public.places;
  v_moved boolean;
begin
  select * into v_old from public.places p where p.id = p_place and p.couple_id = v_couple and p.created_by = v_me;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- less than five metres is the same spot: the exact old one stays, so the other phone keeps its circle
  v_moved := private.metres(v_old.lat, v_old.lng, p_lat, p_lng) >= 5;
  if v_moved then
    -- somewhere else now, so "is at" no longer holds
    delete from public.place_events e where e.place_id = p_place;
  end if;
  update public.places p
  set name = v_name, icon = p_icon, radius_m = p_radius_m, active = coalesce(p_active, true),
    lat = case when v_moved then p_lat else p.lat end, lng = case when v_moved then p_lng else p.lng end,
    closed_at = case when p.active and not coalesce(p_active, true) then now() else p.closed_at end
  where p.id = p_place;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
end
$$;

-- H2: how old the other position may be ------------------------------------------------------------------------------

-- "We are together" needs to know where my partner is now: ten minutes at most. The app has the same number (Together.FRESH).
create function private.location_fresh(p public.live_locations) returns boolean
language sql stable set search_path = ''
as $$ select p.updated_at > now() - interval '10 minutes' $$;

-- After every report of a trip: tells the other phone once when I am within a kilometre, and ends the trip when we are
-- together. The other position is the last one known, so arriving works while their app is closed (D-322), but
-- - one older than a day says nothing about today, and
-- - one older than ten minutes near which the trip began says nothing until I have been away from it.
-- A trip that starts close by skips "almost there", and one that starts together ends without a word.
create or replace function private.trip_progress(p_couple uuid, p_me uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_trip public.location_consent;
  v_mine public.live_locations;
  v_theirs public.live_locations;
  v_gap double precision;
  v_near boolean;
begin
  select * into v_trip from public.location_consent c where c.couple_id = p_couple and c.user_id = p_me;
  select * into v_mine from public.live_locations l where l.user_id = p_me;
  select * into v_theirs from public.live_locations l
  where l.couple_id = p_couple and l.user_id <> p_me and l.expires_at > now() and l.updated_at > now() - interval '24 hours';
  if not found then
    return;
  end if;
  v_gap := private.location_gap(v_mine, v_theirs);
  -- 200 metres and not "together": readings indoors jump, and that is no journey
  if v_trip.trip_near is null and not private.location_fresh(v_theirs) and v_gap <= 200 then
    return;
  end if;
  if private.location_together(v_mine, v_theirs) then
    perform private.end_trip(p_couple, p_me);
    if v_trip.trip_near is null then
      perform private.emit(p_couple, p_me, 'location_changed', null, null, '{}'::jsonb, true);
    else
      perform private.emit(p_couple, p_me, 'trip_arrived', null, null);
    end if;
    return;
  end if;
  v_near := coalesce(v_trip.trip_near, false) or v_gap <= 1000;
  if v_near is distinct from v_trip.trip_near then
    update public.location_consent c set trip_near = v_near where c.couple_id = p_couple and c.user_id = p_me;
    -- a push, but no row in the feed: "is there" follows in minutes
    if v_near and not v_trip.trip_near then
      perform private.emit(p_couple, p_me, 'trip_near', null, null, '{}'::jsonb, true);
    end if;
  end if;
end
$$;

create or replace function public.start_on_my_way() returns timestamptz
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_until timestamptz := now() + interval '8 hours';
  v_quiet boolean;
begin
  if not private.location_active(v_couple) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  -- no news: a trip that goes on, one that starts side by side, or (L12) one that was started a moment ago already
  v_quiet := exists (select 1 from public.location_consent c
                     where c.couple_id = v_couple and c.user_id = v_me and c.trip_until > now())
    or exists (select 1 from public.live_locations a, public.live_locations b
               where a.user_id = v_me and b.couple_id = v_couple and b.user_id <> v_me and a.expires_at > now() and b.expires_at > now()
                 and private.location_fresh(b) and private.location_together(a, b))
    or exists (select 1 from public.feed_events e
               where e.couple_id = v_couple and e.actor_id = v_me and e.type = 'trip_started' and e.created_at > now() - interval '10 minutes');
  update public.location_consent c set
    mode_after = case when c.trip_until > now() then c.mode_after else nullif(private.share_mode(c), 'on_my_way') end,
    mode = 'on_my_way', trip_started_at = now(), trip_until = v_until, trip_near = null
  where c.couple_id = v_couple and c.user_id = v_me;
  perform private.emit(v_couple, v_me, case when v_quiet then 'location_changed' else 'trip_started' end, null, null, '{}'::jsonb, true);
  return v_until;
end
$$;

-- L2: who may call what ----------------------------------------------------------------------------------------------

revoke execute on function
  public.create_place(text, double precision, double precision, int, text),
  public.update_place(uuid, text, double precision, double precision, int, text, boolean),
  public.report_place_event(uuid, text, timestamptz), public.start_on_my_way() from public, anon;
grant execute on function
  public.create_place(text, double precision, double precision, int, text),
  public.update_place(uuid, text, double precision, double precision, int, text, boolean),
  public.report_place_event(uuid, text, timestamptz), public.start_on_my_way() to authenticated;
revoke execute on function
  private.check_place(text, text, double precision, double precision, int),
  private.metres(double precision, double precision, double precision, double precision),
  private.location_gap(public.live_locations, public.live_locations), private.location_fresh(public.live_locations),
  private.trip_progress(uuid, uuid), private.forget_positions(uuid), private.location_cleanup(),
  private.location_consent_closed() from public, anon, authenticated;
-- location_state() runs as the reader and needs these three
revoke execute on function private.share_mode(public.location_consent), private.places_to_watch(uuid),
  private.places_closed_at(uuid), private.location_side(uuid, uuid) from public, anon;
grant execute on function private.share_mode(public.location_consent), private.places_to_watch(uuid),
  private.places_closed_at(uuid), private.location_side(uuid, uuid) to authenticated;
