-- M20, Burak's phone test: "always", also with the app closed; a trip that lasts until we are together, tells the other
-- phone when I am close and there, and then goes back to how I shared before (docs/design/06-location.md §3, D-320 to D-323).

alter table public.location_consent drop constraint location_consent_mode_check;
alter table public.location_consent
  -- 'always': my position every minute, also while my app is closed; 'live': while it is open; 'on_my_way': only on a trip
  add constraint location_consent_mode_check check (mode in ('always', 'live', 'on_my_way')),
  -- the mode a trip interrupted
  add column mode_after text check (mode_after in ('always', 'live')),
  -- null: this trip has not been measured yet; false: farther than a kilometre so far; true: close (and told)
  add column trip_near boolean;

-- How somebody shares right now. A trip whose time is up is over, also before the clean-up has seen it.
create function private.share_mode(p public.location_consent) returns text
language sql stable set search_path = ''
as $$ select case when p.trip_until > now() then p.mode else coalesce(p.mode_after, p.mode) end $$;

-- However a trip ends (arrived, stopped, paused, time up, premium gone), the mode from before is back.
create or replace function private.location_consent_closed() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  if not new.consented or new.paused then
    new.trip_until := null;
    delete from public.live_locations l where l.user_id = new.user_id;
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
    -- where I last arrived and have not left
    'at_place', (
      select case when e.kind = 'arrive' then jsonb_build_object('id', e.place_id, 'since', e.created_at) end
      from public.place_events e where e.couple_id = p_couple and e.user_id = p_user
      order by e.created_at desc limit 1))
  from (select 1) one
  left join public.location_consent c on c.couple_id = p_couple and c.user_id = p_user
$$;

-- Yes needs premium; no always works.
create or replace function public.set_location_consent(p_consented boolean, p_mode text default null) returns jsonb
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
  if p_mode is not null and p_mode not in ('always', 'live', 'on_my_way') then
    raise exception 'FLOVE:INVALID:mode';
  end if;
  select * into v_old from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me;
  insert into public.location_consent as c (couple_id, user_id, consented, mode, asked_at)
  values (v_couple, v_me, p_consented, coalesce(p_mode, 'live'), case when p_consented then now() end)
  on conflict (couple_id, user_id) do update set
    consented = excluded.consented, mode = coalesce(p_mode, c.mode),
    -- choosing a mode during a trip ends the trip; choosing "only on my way" keeps it and stays there afterwards
    mode_after = case when p_mode is null then c.mode_after end,
    trip_until = case when p_mode is null or p_mode = 'on_my_way' then c.trip_until end,
    -- a new yes starts fresh; it never stays paused from last time
    paused = c.paused and c.consented and excluded.consented,
    asked_at = case when excluded.consented and c.consented then c.asked_at else excluded.asked_at end;
  -- outside a trip, "only on my way" has no position to show
  if p_mode = 'on_my_way' then
    delete from public.live_locations l using public.location_consent c
    where l.user_id = v_me and c.couple_id = v_couple and c.user_id = v_me and coalesce(c.trip_until <= now(), true);
  end if;
  if coalesce(v_old.consented, false) <> p_consented then
    select exists (select 1 from public.location_consent c
                   where c.couple_id = v_couple and c.user_id <> v_me and c.consented) into v_both;
    perform private.emit(v_couple, v_me, 'location_consent_changed', null, null,
      jsonb_build_object('on', p_consented, 'both', p_consented and v_both));
  elsif p_mode is not null and (p_mode is distinct from v_old.mode or v_old.mode_after is not null) and v_old.consented then
    perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  end if;
  return public.location_state();
end
$$;

-- Together: within 50 metres, or as far as the two phones may be wrong, up to 150 metres. The app has the same rule.
create function private.location_gap(p_a public.live_locations, p_b public.live_locations) returns double precision
language sql immutable set search_path = ''
as $$
  select 2 * 6371000 * asin(least(1, sqrt(
    sin(radians(p_b.lat - p_a.lat) / 2) ^ 2
    + cos(radians(p_a.lat)) * cos(radians(p_b.lat)) * sin(radians(p_b.lng - p_a.lng) / 2) ^ 2)))
$$;
create function private.location_together(p_a public.live_locations, p_b public.live_locations) returns boolean
language sql immutable set search_path = ''
as $$ select private.location_gap(p_a, p_b) <= least(greatest(p_a.accuracy_m + p_b.accuracy_m, 50), 150) $$;

-- After every report of a trip: tells the other phone once when I am within a kilometre, and ends the trip when we are
-- together. The other position is the last one known, so it works while their app is closed. A trip that starts close by
-- skips "almost there", and one that starts together ends without a word.
create function private.trip_progress(p_couple uuid, p_me uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_trip public.location_consent;
  v_mine public.live_locations;
  v_theirs public.live_locations;
  v_near boolean;
begin
  select * into v_trip from public.location_consent c where c.couple_id = p_couple and c.user_id = p_me;
  select * into v_mine from public.live_locations l where l.user_id = p_me;
  select * into v_theirs from public.live_locations l
  where l.couple_id = p_couple and l.user_id <> p_me and l.expires_at > now();
  if not found then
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
  v_near := coalesce(v_trip.trip_near, false) or private.location_gap(v_mine, v_theirs) <= 1000;
  if v_near is distinct from v_trip.trip_near then
    update public.location_consent c set trip_near = v_near where c.couple_id = p_couple and c.user_id = p_me;
    -- a push, but no row in the feed: "is there" follows in minutes
    if v_near and not v_trip.trip_near then
      perform private.emit(p_couple, p_me, 'trip_near', null, null, '{}'::jsonb, true);
    end if;
  end if;
end
$$;

-- True when a trip was running. Who shares only on the way has no position afterwards.
create function private.end_trip(p_couple uuid, p_me uuid) returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_mode text;
begin
  update public.location_consent c set trip_until = null
  where c.couple_id = p_couple and c.user_id = p_me and c.trip_until is not null
  returning c.mode into v_mode;
  if not found then
    return false;
  end if;
  if v_mode = 'on_my_way' then
    delete from public.live_locations where user_id = p_me;
  end if;
  return true;
end
$$;

-- False when nothing was stored because sharing is not on (any more): the phone stops. The last position stays for a week,
-- so a closed app still shows where it was; a position of somebody who shares only on the way ends with the trip.
create or replace function public.report_location(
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
  -- a trip can end with this report: then the couple is locked first, in the order every other change takes
  if exists (select 1 from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me and c.trip_until > now()) then
    perform private.location_couple(false);
  end if;
  -- shared lock: a pause or a stop that runs now is either before this report or deletes what it wrote
  select * into v_mine from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me for share;
  if not private.location_active(v_couple) then
    return false;
  end if;
  if coalesce(v_mine.mode_after, v_mine.mode) in ('always', 'live') then
    v_until := now() + interval '7 days';
  elsif v_mine.trip_until > now() then
    v_until := v_mine.trip_until;
  else
    return false;
  end if;
  insert into public.live_locations as l (user_id, couple_id, lat, lng, accuracy_m, battery, updated_at, expires_at)
  values (v_me, v_couple, p_lat, p_lng, greatest(coalesce(p_accuracy, 0), 0),
          case when p_battery between 0 and 100 then p_battery end, now(), least(v_until, greatest(coalesce(p_expires_at, v_until), now() + interval '1 minute')))
  on conflict (user_id) do update set couple_id = excluded.couple_id, lat = excluded.lat, lng = excluded.lng,
    accuracy_m = excluded.accuracy_m, battery = excluded.battery, updated_at = excluded.updated_at, expires_at = excluded.expires_at;
  if v_mine.trip_until > now() then
    perform private.trip_progress(v_couple, v_me);
  end if;
  return true;
end
$$;

-- A trip lasts until we are together, eight hours at most. It switches my own mode; my partner's stays as it is.
create or replace function public.start_on_my_way() returns timestamptz
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_until timestamptz := now() + interval '8 hours';
begin
  if not private.location_active(v_couple) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  update public.location_consent c set
    mode_after = case when c.trip_until > now() then c.mode_after else nullif(private.share_mode(c), 'on_my_way') end,
    mode = 'on_my_way', trip_started_at = now(), trip_until = v_until, trip_near = null
  where c.couple_id = v_couple and c.user_id = v_me;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  return v_until;
end
$$;

create or replace function public.stop_on_my_way() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(false);
begin
  if private.end_trip(v_couple, v_me) then
    perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  end if;
end
$$;

revoke execute on function private.location_gap(public.live_locations, public.live_locations),
  private.location_together(public.live_locations, public.live_locations), private.trip_progress(uuid, uuid),
  private.end_trip(uuid, uuid) from public, anon, authenticated;

-- Push ---------------------------------------------------------------------------------------------------------------

insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('trip_near', 'notif_trip_near_title', 'notif_trip_near_body', 'map', false),
  ('trip_arrived', 'notif_trip_arrived_title', 'notif_trip_arrived_body', 'map', false);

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
    -- "is there" replaces "is almost there"
    when new.type in ('trip_near', 'trip_arrived') then 'trip:' || new.actor_id::text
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
      silent, quiet, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, new.type, v_title_key, v_body_key, v_args,
      v_link, v_collapse, (private.quiet_now(v_recipient, now()) and new.type not in ('trip_near', 'trip_arrived'))
        -- M20: a pause, a stop and a changed place only wake the phone; nobody is told off by a notification
        or new.type = 'location_changed' or (new.type = 'location_consent_changed' and new.payload ->> 'on' = 'false'),
      -- somebody on the way to me is news also in quiet hours, but without a sound
      new.type in ('trip_near', 'trip_arrived') and private.quiet_now(v_recipient, now()), v_key, v_status, now()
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
