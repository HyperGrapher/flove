-- M20, Burak's phone test: a place belongs to the one who made it. It tells only them when their partner arrives and leaves,
-- and nobody else sees it. A trip now also tells the other phone when it starts (docs/design/06-location.md, D-327, D-328).

-- Rows for one of us -------------------------------------------------------------------------------------------------

alter table public.feed_events add column only_for uuid references public.profiles (id) on delete cascade;
alter policy feed_events_select_member on public.feed_events
  using (couple_id = (select private.my_couple_id()) and (only_for is null or only_for = (select auth.uid())));

-- until now everybody saw them
update public.feed_events e set only_for = m.user_id
from public.couple_members m
where e.type in ('place_arrive', 'place_leave') and m.couple_id = e.couple_id and m.user_id <> e.actor_id;

-- Places so far: "both" and "partner" stay with their maker. "Only me" told the partner, so it becomes the partner's.
update public.places p set created_by = m.user_id
from public.couple_members m
where p.for_user = p.created_by and m.couple_id = p.couple_id and m.left_at is null and m.user_id <> p.created_by;
update public.places p set for_user = m.user_id
from public.couple_members m
where m.couple_id = p.couple_id and m.left_at is null and m.user_id <> p.created_by;
delete from public.place_events e using public.places p where p.id = e.place_id and e.user_id is distinct from p.for_user;
delete from public.places where created_by is null or for_user is null or for_user = created_by;
alter table public.places
  alter column created_by set not null,
  alter column for_user set not null,
  drop constraint places_created_by_fkey,
  add constraint places_created_by_fkey foreign key (created_by) references public.profiles (id) on delete cascade,
  add constraint places_about_the_other check (for_user <> created_by);

drop policy places_members on public.places;
create policy places_mine on public.places for select to authenticated
  using (created_by = (select auth.uid()) and couple_id = (select private.my_couple_id()));
drop policy place_events_members on public.place_events;
-- where my partner arrived at my places, and my own comings and goings
create policy place_events_mine on public.place_events for select to authenticated
  using (couple_id = (select private.my_couple_id()) and (
    user_id = (select auth.uid())
    or exists (select 1 from public.places p where p.id = place_id and p.created_by = (select auth.uid()))));

-- What the phone needs to notice that I arrive or leave: the circle, without the name, the picture or anything to show.
create function private.places_to_watch(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', p.id, 'lat', p.lat, 'lng', p.lng, 'radius_m', p.radius_m) order by p.created_at, p.id), '[]'::jsonb)
  from public.places p where p.couple_id = p_couple and p.for_user = auth.uid() and p.active
$$;
create or replace function private.place_json(p_place public.places) returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object('id', p_place.id, 'name', p_place.name, 'icon', p_place.icon, 'lat', p_place.lat, 'lng', p_place.lng,
    'radius_m', p_place.radius_m, 'active', p_place.active)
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
      select case when e.kind = 'arrive' then jsonb_build_object('id', e.place_id, 'since', e.created_at) end
      from public.place_events e join public.places p on p.id = e.place_id
      where e.couple_id = p_couple and e.user_id = p_user and p.created_by = auth.uid()
      order by e.created_at desc limit 1))
  from (select 1) one
  left join public.location_consent c on c.couple_id = p_couple and c.user_id = p_user
$$;

create or replace function public.location_state() returns jsonb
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
                        from public.places p where p.couple_id = v_couple and p.created_by = v_me), '[]'::jsonb),
    'watch', private.places_to_watch(v_couple));
end
$$;

-- Mine to make, change and delete -------------------------------------------------------------------------------------

drop function public.create_place(text, double precision, double precision, int, text, text);
drop function public.update_place(uuid, text, double precision, double precision, int, text, text, boolean);
drop function private.check_place(text, text, double precision, double precision, int, text);
drop function private.place_person(uuid, text);

create function private.check_place(p_name text, p_icon text, p_lat double precision, p_lng double precision, p_radius_m int)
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
  return v_name;
end
$$;

-- Always about my partner; five each.
create function public.create_place(
  p_name text, p_lat double precision, p_lng double precision, p_radius_m int default 200, p_icon text default 'pin'
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_name text := private.check_place(p_name, p_icon, p_lat, p_lng, p_radius_m);
  v_id uuid;
begin
  if not private.places_enabled() then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if (select count(*) from public.places p where p.couple_id = v_couple and p.created_by = v_me) >= 5 then
    raise exception 'FLOVE:LIMIT_REACHED:places';
  end if;
  insert into public.places (couple_id, created_by, name, icon, lat, lng, radius_m, for_user)
  values (v_couple, v_me, v_name, p_icon, p_lat, p_lng, p_radius_m, private.partner_id(v_couple))
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
  return v_id;
end
$$;

create function public.update_place(
  p_place uuid, p_name text, p_lat double precision, p_lng double precision, p_radius_m int, p_icon text, p_active boolean default true
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_name text := private.check_place(p_name, p_icon, p_lat, p_lng, p_radius_m);
begin
  -- somewhere else now, so "is at" no longer holds
  delete from public.place_events e using public.places p
  where p.id = p_place and p.couple_id = v_couple and p.created_by = v_me and e.place_id = p.id and (p.lat <> p_lat or p.lng <> p_lng);
  update public.places p
  set name = v_name, icon = p_icon, lat = p_lat, lng = p_lng, radius_m = p_radius_m, active = coalesce(p_active, true)
  where p.id = p_place and p.couple_id = v_couple and p.created_by = v_me;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
end
$$;

create or replace function public.delete_place(p_place uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(false);
begin
  delete from public.places p where p.id = p_place and p.couple_id = v_couple and p.created_by = v_me;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.emit(v_couple, v_me, 'location_changed', null, null, '{}'::jsonb, true);
end
$$;

-- From the geofence of the phone that moved, maybe later when it was offline. Only the one who made the place is told. False
-- when there is nothing new to tell: the same thing twice, a place that is off, or news older than six hours.
create or replace function public.report_place_event(p_place uuid, p_kind text, p_at timestamptz default null) returns boolean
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
  select * into v_place from public.places p where p.id = p_place and p.couple_id = v_couple and p.for_user = v_me;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  select * into v_last from public.place_events e where e.user_id = v_me and e.place_id = p_place order by e.created_at desc limit 1;
  if not v_place.active or v_at < now() - interval '6 hours' or v_last.kind = p_kind or v_last.created_at >= v_at then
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

create or replace function public.export_my_data() returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select private.export_my_data() || jsonb_build_object(
    'location', (
      select jsonb_build_object('sharing', c.consented, 'mode', c.mode, 'paused', c.paused, 'position', (
        select jsonb_build_object('lat', l.lat, 'lng', l.lng, 'at', l.updated_at) from public.live_locations l where l.user_id = c.user_id))
      from public.location_consent c where c.user_id = auth.uid()),
    'places', coalesce((select jsonb_agg(private.place_json(p) - 'id' order by p.created_at) from public.places p), '[]'::jsonb),
    -- when I arrived and left; where is my partner's place, which is private
    'my_place_events', coalesce((
      select jsonb_agg(jsonb_build_object('kind', e.kind, 'at', e.created_at) order by e.created_at)
      from public.place_events e where e.user_id = auth.uid()), '[]'::jsonb),
    'memory_places', coalesce((
      select jsonb_agg(jsonb_build_object('title', m.title, 'day', m.happened_on, 'lat', m.lat, 'lng', m.lng) order by m.happened_on)
      from public.memories m where m.lat is not null), '[]'::jsonb),
    'earlier_memory_places', private.export_earlier_memory_places())
$$;

-- Memories on the map are premium. A spot from before stays, also when something else is edited, and can be taken off.
create or replace function private.set_memory_position(p_memory uuid, p_lat double precision, p_lng double precision) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_memory public.memories;
begin
  if (p_lat is null) <> (p_lng is null) or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
    raise exception 'FLOVE:INVALID:position';
  end if;
  select * into v_memory from public.memories m where m.id = p_memory;
  if v_memory.lat is not distinct from p_lat and v_memory.lng is not distinct from p_lng then
    return;
  end if;
  if p_lat is not null and not public.is_premium(v_memory.couple_id) then
    raise exception 'FLOVE:PREMIUM_REQUIRED';
  end if;
  update public.memories set lat = p_lat, lng = p_lng where id = p_memory;
end
$$;

-- "Deniz is on the way" -----------------------------------------------------------------------------------------------

insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('trip_started', 'notif_trip_started_title', 'notif_trip_started_body', 'map', false);

create or replace function public.start_on_my_way() returns timestamptz
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.location_couple(true);
  v_until timestamptz := now() + interval '8 hours';
  v_running boolean;
  v_together boolean;
begin
  if not private.location_active(v_couple) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  select c.trip_until > now() into v_running from public.location_consent c where c.couple_id = v_couple and c.user_id = v_me;
  select private.location_together(a, b) into v_together
  from public.live_locations a, public.live_locations b
  where a.user_id = v_me and b.couple_id = v_couple and b.user_id <> v_me and a.expires_at > now() and b.expires_at > now();
  update public.location_consent c set
    mode_after = case when c.trip_until > now() then c.mode_after else nullif(private.share_mode(c), 'on_my_way') end,
    mode = 'on_my_way', trip_started_at = now(), trip_until = v_until, trip_near = null
  where c.couple_id = v_couple and c.user_id = v_me;
  -- a trip that goes on, or one that starts side by side, is no news
  perform private.emit(v_couple, v_me,
    case when coalesce(v_running, false) or coalesce(v_together, false) then 'location_changed' else 'trip_started' end,
    null, null, '{}'::jsonb, true);
  return v_until;
end
$$;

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
    -- "is there" replaces "is almost there", which replaces "is on the way"
    when new.type in ('trip_started', 'trip_near', 'trip_arrived') then 'trip:' || new.actor_id::text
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
      and (new.only_for is null or cm.user_id = new.only_for)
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
      v_link, v_collapse, (private.quiet_now(v_recipient, now()) and new.type not in ('trip_started', 'trip_near', 'trip_arrived'))
        -- M20: a pause, a stop and a changed place only wake the phone; nobody is told off by a notification
        or new.type = 'location_changed' or (new.type = 'location_consent_changed' and new.payload ->> 'on' = 'false'),
      -- somebody on the way to me is news also in quiet hours, but without a sound
      new.type in ('trip_started', 'trip_near', 'trip_arrived') and private.quiet_now(v_recipient, now()), v_key, v_status, now()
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
