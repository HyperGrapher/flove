-- M13: the shared calendar (docs/plan/M13-calendar.md, docs/design/02-backend.md 4.9, decisions D-178 to D-186).
-- Events belong to the couple. The creator plans an event for "me", "partner" or "both" (who the attendees are, seen
-- from the creator); each attendee answers yes, maybe or no. Birthdays (yearly, from the profiles) and the anniversary
-- (yearly, from couples.together_since) are made by triggers, updated in place and can only be hidden. Recurrence is
-- weekly, monthly or yearly and is expanded in SQL in the couple's time zone (events_between, next_together, the
-- reminder job). Writes go through functions (validation, limits, feed events), so the tables are select-only.

create table public.events (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  -- null for the automatic events (birthdays and the anniversary), which nobody owns
  created_by uuid references public.profiles (id) on delete cascade,
  title text not null check (char_length(title) between 1 and 80),
  notes text check (notes is null or char_length(notes) between 1 and 1000),
  starts_at timestamptz not null,
  ends_at timestamptz,
  all_day boolean not null default false,
  kind text not null check (kind in ('date', 'plan', 'trip', 'birthday', 'anniversary', 'other')),
  -- "We'll be together": counts for the countdown on Home (next_together)
  together boolean not null default false,
  recurrence text not null default 'none' check (recurrence in ('none', 'weekly', 'monthly', 'yearly')),
  -- the attendees, seen from the creator: me, the partner, or both
  who text not null default 'both' check (who in ('me', 'partner', 'both')),
  -- minutes before the start: at the time, 10 minutes, 30 minutes, 1 hour, 2 hours, 1 day
  reminders int[] not null default '{}' check (reminders <@ array[0, 10, 30, 60, 120, 1440] and cardinality(reminders) <= 6),
  auto boolean not null default false,
  -- which automatic event this is: 'birthday:<profile id>' or 'anniversary'. Unique per couple, so a re-sync updates it.
  auto_key text,
  -- the person of a birthday (null otherwise); the app shows the name from the profile
  person_id uuid references public.profiles (id) on delete cascade,
  -- an automatic event can be hidden for the couple (it stays hidden through every re-sync)
  hidden boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint events_ends_after_start check (ends_at is null or ends_at >= starts_at),
  constraint events_auto_shape check (
    (auto and created_by is null and auto_key is not null) or (not auto and created_by is not null and auto_key is null)
  ),
  constraint events_auto_key_unique unique (couple_id, auto_key)
);
create index events_couple_starts_idx on public.events (couple_id, starts_at);

create table public.event_responses (
  event_id uuid not null references public.events (id) on delete cascade,
  couple_id uuid not null references public.couples (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  status text not null check (status in ('yes', 'maybe', 'no')),
  updated_at timestamptz not null default now(),
  primary key (event_id, user_id)
);

-- One row per reminder that was sent: the job never sends the same reminder twice (dedupe).
create table public.event_reminders_sent (
  event_id uuid not null references public.events (id) on delete cascade,
  occurrence date not null,
  minutes int not null,
  sent_at timestamptz not null default now(),
  primary key (event_id, occurrence, minutes)
);

alter table public.events enable row level security;
alter table public.event_responses enable row level security;
alter table public.event_reminders_sent enable row level security;

revoke all on public.events, public.event_responses, public.event_reminders_sent from anon, authenticated;
grant select on public.events, public.event_responses to authenticated;

create policy events_select on public.events for select to authenticated
  using (couple_id = (select private.my_couple_id()));

create policy event_responses_select on public.event_responses for select to authenticated
  using (couple_id = (select private.my_couple_id()));

-- Helpers -----------------------------------------------------------------------------------------------------------

-- The occurrences of one event whose day (in the couple's time zone) is between p_from and p_to, inclusive. The local
-- time of the first start is kept, so an event at 20:00 stays at 20:00 across daylight saving changes. Weekly steps
-- keep the weekday. Monthly and yearly steps keep the day of the month, and a day that the month does not have falls
-- on its last day (31 January monthly is 28 February; a 29 February birthday falls on 28 February in other years).
create function private.event_occurrences(p_event public.events, p_tz text, p_from date, p_to date)
returns table (occurrence date, starts_at timestamptz, ends_at timestamptz)
language plpgsql stable set search_path = ''
as $$
declare
  v_local timestamp := p_event.starts_at at time zone p_tz;
  v_base date := v_local::date;
  v_time time := v_local::time;
  v_length interval := p_event.ends_at - p_event.starts_at;
  v_base_month int := extract(year from v_local)::int * 12 + extract(month from v_local)::int - 1;
  v_k int;
  v_k_from int := 0;
  v_k_to int := -1;
  v_month date;
  v_day date;
begin
  if p_to < p_from then
    return;
  end if;
  case p_event.recurrence
    when 'none' then
      v_k_from := 0;
      v_k_to := 0;
    when 'weekly' then
      v_k_from := greatest(0, floor((p_from - v_base)::numeric / 7)::int - 1);
      v_k_to := floor((p_to - v_base)::numeric / 7)::int;
    when 'monthly' then
      v_k_from := greatest(0, extract(year from p_from)::int * 12 + extract(month from p_from)::int - 1 - v_base_month - 1);
      v_k_to := extract(year from p_to)::int * 12 + extract(month from p_to)::int - 1 - v_base_month;
    else
      v_k_from := greatest(0, extract(year from p_from)::int - extract(year from v_local)::int - 1);
      v_k_to := extract(year from p_to)::int - extract(year from v_local)::int;
  end case;

  for v_k in v_k_from .. v_k_to loop
    case p_event.recurrence
      when 'none' then
        v_day := v_base;
      when 'weekly' then
        v_day := v_base + 7 * v_k;
      when 'monthly' then
        v_month := make_date((v_base_month + v_k) / 12, (v_base_month + v_k) % 12 + 1, 1);
        v_day := v_month + (least(extract(day from v_local)::int, extract(day from (v_month + interval '1 month')::date - 1)::int) - 1);
      else
        v_month := make_date(extract(year from v_local)::int + v_k, extract(month from v_local)::int, 1);
        v_day := v_month + (least(extract(day from v_local)::int, extract(day from (v_month + interval '1 month')::date - 1)::int) - 1);
    end case;
    if v_day between p_from and p_to then
      occurrence := v_day;
      starts_at := (v_day + v_time) at time zone p_tz;
      ends_at := case when v_length is null then null else starts_at + v_length end;
      return next;
    end if;
  end loop;
  return;
end
$$;

-- Whether a user is an attendee of an event: the creator when "me" or "both", the other member when "partner" or "both".
create function private.is_event_attendee(p_event uuid, p_user uuid) returns boolean
language sql stable set search_path = ''
as $$
  select exists (
    select 1
    from public.events e
    where e.id = p_event
      and ((e.who in ('me', 'both') and e.created_by = p_user)
        or (e.who in ('partner', 'both') and e.created_by is distinct from p_user))
  )
$$;

-- The shared rules of create and update (the same messages for both).
create function private.check_event_fields(
  p_title text, p_notes text, p_starts_at timestamptz, p_ends_at timestamptz,
  p_kind text, p_recurrence text, p_who text, p_reminders int[]
) returns void
language plpgsql immutable set search_path = ''
as $$
begin
  if p_title is null or char_length(p_title) not between 1 and 80 then
    raise exception 'FLOVE:INVALID:title';
  end if;
  if p_notes is not null and char_length(p_notes) > 1000 then
    raise exception 'FLOVE:INVALID:notes';
  end if;
  if p_starts_at is null then
    raise exception 'FLOVE:INVALID:starts_at';
  end if;
  if p_ends_at is not null and p_ends_at < p_starts_at then
    raise exception 'FLOVE:INVALID:ends_at';
  end if;
  if p_kind is null or p_kind not in ('date', 'plan', 'trip', 'birthday', 'anniversary', 'other') then
    raise exception 'FLOVE:INVALID:kind';
  end if;
  if p_recurrence is null or p_recurrence not in ('none', 'weekly', 'monthly', 'yearly') then
    raise exception 'FLOVE:INVALID:recurrence';
  end if;
  if p_who is null or p_who not in ('me', 'partner', 'both') then
    raise exception 'FLOVE:INVALID:who';
  end if;
  if p_reminders is null or not (p_reminders <@ array[0, 10, 30, 60, 120, 1440]) or cardinality(p_reminders) > 6 then
    raise exception 'FLOVE:INVALID:reminders';
  end if;
end
$$;

-- Birthdays and the anniversary of one couple: created when missing, updated in place when a birthday or the start
-- date changes, removed when a birthday is cleared. Hidden stays as it is. Emits one silent event_changed when a row
-- changed, so the other phone's calendar refetches.
create function private.sync_auto_events(p_couple uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_tz text;
  v_together date;
  v_rows int;
  v_changed boolean := false;
  r record;
begin
  select c.timezone, c.together_since into v_tz, v_together
  from public.couples c
  where c.id = p_couple and c.status = 'active';
  if not found then
    return;
  end if;

  for r in
    select p.id, p.display_name, p.birthday
    from public.couple_members cm
    join public.profiles p on p.id = cm.user_id
    where cm.couple_id = p_couple and cm.left_at is null
  loop
    if r.birthday is null then
      delete from public.events e where e.couple_id = p_couple and e.auto_key = 'birthday:' || r.id::text;
      get diagnostics v_rows = row_count;
      v_changed := v_changed or v_rows > 0;
    else
      insert into public.events as e (
        couple_id, created_by, title, starts_at, all_day, kind, together, recurrence, who, reminders, auto, auto_key, person_id
      ) values (
        p_couple, null, coalesce(r.display_name, 'Birthday'), r.birthday::timestamp at time zone v_tz, true, 'birthday',
        false, 'yearly', 'both', '{}', true, 'birthday:' || r.id::text, r.id
      )
      on conflict (couple_id, auto_key) do update
        set title = excluded.title, starts_at = excluded.starts_at, updated_at = now()
        where e.title is distinct from excluded.title or e.starts_at is distinct from excluded.starts_at;
      get diagnostics v_rows = row_count;
      v_changed := v_changed or v_rows > 0;
    end if;
  end loop;

  if v_together is not null then
    insert into public.events as e (
      couple_id, created_by, title, starts_at, all_day, kind, together, recurrence, who, reminders, auto, auto_key
    ) values (
      p_couple, null, 'Anniversary', v_together::timestamp at time zone v_tz, true, 'anniversary',
      false, 'yearly', 'both', '{}', true, 'anniversary'
    )
    on conflict (couple_id, auto_key) do update
      set starts_at = excluded.starts_at, updated_at = now()
      where e.starts_at is distinct from excluded.starts_at;
    get diagnostics v_rows = row_count;
    v_changed := v_changed or v_rows > 0;
  end if;

  if v_changed then
    perform private.emit(p_couple, null, 'event_changed', null, null, '{}'::jsonb, true);
  end if;
end
$$;

create function private.events_sync_on_member() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.sync_auto_events(new.couple_id);
  return null;
end
$$;

create function private.events_sync_on_couple() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.sync_auto_events(new.id);
  return null;
end
$$;

create function private.events_sync_on_profile() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid;
begin
  for v_couple in
    select cm.couple_id from public.couple_members cm where cm.user_id = new.id and cm.left_at is null
  loop
    perform private.sync_auto_events(v_couple);
  end loop;
  return null;
end
$$;

-- Pairing (accept_invite inserts the members), a new start date and a birthday make the automatic events.
create trigger couple_members_sync_events after insert on public.couple_members
  for each row execute function private.events_sync_on_member();
create trigger couples_sync_events after update of together_since on public.couples
  for each row when (old.together_since is distinct from new.together_since)
  execute function private.events_sync_on_couple();
create trigger profiles_sync_events after update of birthday on public.profiles
  for each row when (old.birthday is distinct from new.birthday)
  execute function private.events_sync_on_profile();

-- Functions (the app's calls) ---------------------------------------------------------------------------------------

create function public.create_event(
  p_title text, p_notes text, p_starts_at timestamptz, p_ends_at timestamptz,
  p_all_day boolean default false, p_kind text default 'plan', p_together boolean default false,
  p_recurrence text default 'none', p_who text default 'both', p_reminders int[] default '{}'
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_id uuid;
  v_title text := btrim(p_title);
  v_notes text := nullif(btrim(p_notes), '');
  v_reminders int[] := coalesce(p_reminders, '{}');
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  perform private.check_event_fields(v_title, v_notes, p_starts_at, p_ends_at, p_kind, p_recurrence, p_who, v_reminders);

  insert into public.events (
    couple_id, created_by, title, notes, starts_at, ends_at, all_day, kind, together, recurrence, who, reminders
  ) values (
    v_couple, v_me, v_title, v_notes, p_starts_at, p_ends_at, coalesce(p_all_day, false), p_kind,
    coalesce(p_together, false), p_recurrence, p_who, v_reminders
  )
  returning id into v_id;

  perform private.emit(v_couple, v_me, 'event_created', 'event', v_id, jsonb_build_object('title', v_title));
  return v_id;
end
$$;

create function public.update_event(
  p_id uuid, p_title text, p_notes text, p_starts_at timestamptz, p_ends_at timestamptz,
  p_all_day boolean default false, p_kind text default 'plan', p_together boolean default false,
  p_recurrence text default 'none', p_who text default 'both', p_reminders int[] default '{}'
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_row public.events;
  v_title text := btrim(p_title);
  v_notes text := nullif(btrim(p_notes), '');
  v_reminders int[] := coalesce(p_reminders, '{}');
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select * into v_row from public.events e where e.id = p_id and e.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- the creator edits; automatic events cannot be edited, only hidden
  if v_row.auto or v_row.created_by is distinct from v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  perform private.check_event_fields(v_title, v_notes, p_starts_at, p_ends_at, p_kind, p_recurrence, p_who, v_reminders);

  update public.events
  set title = v_title, notes = v_notes, starts_at = p_starts_at, ends_at = p_ends_at,
      all_day = coalesce(p_all_day, false), kind = p_kind, together = coalesce(p_together, false),
      recurrence = p_recurrence, who = p_who, reminders = v_reminders, updated_at = now()
  where id = p_id;

  perform private.emit(v_couple, v_me, 'event_updated', 'event', p_id, jsonb_build_object('title', v_title));
end
$$;

create function public.delete_event(p_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_row public.events;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select * into v_row from public.events e where e.id = p_id and e.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.auto or v_row.created_by is distinct from v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  delete from public.events where id = p_id;
  perform private.emit(v_couple, v_me, 'event_changed', null, null, '{}'::jsonb, true);
end
$$;

-- Hides or shows an automatic event for the couple (birthdays and the anniversary are never deleted).
create function public.set_event_hidden(p_id uuid, p_hidden boolean) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_row public.events;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select * into v_row from public.events e where e.id = p_id and e.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if not v_row.auto then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  update public.events set hidden = coalesce(p_hidden, true), updated_at = now() where id = p_id;
  perform private.emit(v_couple, v_me, 'event_changed', null, null, '{}'::jsonb, true);
end
$$;

-- An attendee answers yes, maybe or no. The partner sees the answer in the feed (no push).
create function public.respond_event(p_id uuid, p_status text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_row public.events;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_status is null or p_status not in ('yes', 'maybe', 'no') then
    raise exception 'FLOVE:INVALID:status';
  end if;
  select * into v_row from public.events e where e.id = p_id and e.couple_id = v_couple and not e.hidden;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.auto then
    raise exception 'FLOVE:INVALID:event';
  end if;
  if not private.is_event_attendee(p_id, v_me) then
    raise exception 'FLOVE:FORBIDDEN';
  end if;

  insert into public.event_responses (event_id, couple_id, user_id, status)
  values (p_id, v_couple, v_me, p_status)
  on conflict (event_id, user_id) do update set status = excluded.status, updated_at = now();

  perform private.emit(v_couple, v_me, 'event_response', 'event', p_id,
    jsonb_build_object('title', v_row.title, 'status', p_status));
end
$$;

-- My birthday (null clears it). The calendar gets the automatic birthday events through the trigger on profiles.
create function public.set_birthday(p_day date) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  if p_day is not null and (p_day > current_date + 1 or p_day < date '1900-01-01') then
    raise exception 'FLOVE:INVALID:birthday';
  end if;
  update public.profiles set birthday = p_day where id = v_me;
end
$$;

-- The events of the couple that happen between two days (inclusive, in the couple's time zone), one row per occurrence,
-- with each side's answer. Hidden events are left out. The range is at most 800 days.
create function public.events_between(p_from date, p_to date)
returns table (
  event_id uuid, title text, notes text, kind text, all_day boolean, together boolean, recurrence text, who text,
  reminders int[], auto boolean, person_id uuid, created_by uuid, occurrence date, starts_at timestamptz,
  ends_at timestamptz, my_response text, partner_response text
)
language plpgsql stable security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_tz text;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_from is null or p_to is null or p_to < p_from or p_to - p_from > 800 then
    raise exception 'FLOVE:INVALID:range';
  end if;
  select c.timezone into v_tz from public.couples c where c.id = v_couple;

  return query
    select e.id, e.title, e.notes, e.kind, e.all_day, e.together, e.recurrence, e.who, e.reminders, e.auto,
           e.person_id, e.created_by, o.occurrence, o.starts_at, o.ends_at,
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id = v_me),
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id is distinct from v_me)
    from public.events e
    cross join lateral private.event_occurrences(e, v_tz, p_from, p_to) o
    where e.couple_id = v_couple and not e.hidden
    order by o.occurrence, o.starts_at, e.title, e.id;
end
$$;

-- The next occurrence of an event flagged "We'll be together" (not hidden). An all-day event of today still counts.
create function public.next_together()
returns table (event_id uuid, title text, kind text, all_day boolean, starts_at timestamptz)
language plpgsql stable security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_couple uuid := private.my_couple_id();
  v_tz text;
  v_now timestamptz := now();
  v_today date;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select c.timezone into v_tz from public.couples c where c.id = v_couple;
  v_today := (v_now at time zone v_tz)::date;

  return query
    select e.id, e.title, e.kind, e.all_day, o.starts_at
    from public.events e
    cross join lateral private.event_occurrences(e, v_tz, v_today - 1, v_today + 3660) o
    where e.couple_id = v_couple and e.together and not e.hidden
      and (o.starts_at >= v_now or (e.all_day and o.occurrence >= v_today))
    order by o.starts_at, e.id
    limit 1;
end
$$;

-- The couple's events (not hidden) with the answers, one row each, for the app's offline copy and the feed's "Needs
-- you" rule. The calendar itself reads events_between.
create function public.event_list()
returns table (event_id uuid, created_by uuid, who text, starts_at timestamptz, my_response text, partner_response text)
language plpgsql stable security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  return query
    select e.id, e.created_by, e.who, e.starts_at,
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id = v_me),
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id is distinct from v_me)
    from public.events e
    where e.couple_id = v_couple and not e.hidden
    order by e.starts_at, e.id;
end
$$;

-- One event in full (the editor and the detail screen): every field of the row and the answers. The starts_at is the
-- first occurrence (the base), not the occurrence of a day. Any member of the couple may read it.
create function public.get_event(p_id uuid)
returns table (
  event_id uuid, title text, notes text, kind text, all_day boolean, together boolean, recurrence text, who text,
  reminders int[], auto boolean, person_id uuid, created_by uuid, starts_at timestamptz, ends_at timestamptz,
  hidden boolean, my_response text, partner_response text
)
language plpgsql stable security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  return query
    select e.id, e.title, e.notes, e.kind, e.all_day, e.together, e.recurrence, e.who, e.reminders, e.auto, e.person_id,
           e.created_by, e.starts_at, e.ends_at, e.hidden,
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id = v_me),
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id is distinct from v_me)
    from public.events e
    where e.id = p_id and e.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
end
$$;

-- Reminders -------------------------------------------------------------------------------------------------------

-- The job every 5 minutes. A reminder is due for an occurrence from its time (start minus the offset) until five
-- minutes after the start. Five-minute ticks cover that window, so every reminder is caught once; the table
-- event_reminders_sent dedupes it. The attendees get it (their "event_reminder" switch decides), quiet hours make it
-- silent, and each outbox row is posted at once like a feed push.
create function private.send_event_reminders(p_now timestamptz default now()) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  r record;
  a record;
  v_rows int;
  v_outbox uuid;
  v_status text;
begin
  for r in
    select ev.id as event_id, ev.title, ev.who, ev.created_by, ev.couple_id, o.occurrence, m.minutes
    from public.events ev
    join public.couples cp on cp.id = ev.couple_id and cp.status = 'active'
    cross join lateral private.event_occurrences(
      ev, cp.timezone, (p_now at time zone cp.timezone)::date - 1, (p_now at time zone cp.timezone)::date + 2) o
    cross join lateral unnest(ev.reminders) as m(minutes)
    where not ev.hidden
      and o.starts_at - make_interval(mins => m.minutes) <= p_now
      and p_now < o.starts_at + interval '5 minutes'
  loop
    begin
      insert into public.event_reminders_sent (event_id, occurrence, minutes)
      values (r.event_id, r.occurrence, r.minutes)
      on conflict do nothing;
      get diagnostics v_rows = row_count;

      if v_rows > 0 then
        for a in
          select cm.user_id, np.types as types
          from public.couple_members cm
          left join public.notification_prefs np on np.user_id = cm.user_id
          where cm.couple_id = r.couple_id and cm.left_at is null
            and ((r.who in ('me', 'both') and cm.user_id = r.created_by)
              or (r.who in ('partner', 'both') and cm.user_id is distinct from r.created_by))
        loop
          v_status := case when coalesce((a.types ->> 'event_reminder')::boolean, true) then 'pending' else 'skipped' end;
          insert into public.notification_outbox (
            user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
            silent, dedupe_key, status, next_attempt_at
          ) values (
            a.user_id, null, 'event_reminder', 'notif_event_reminder_title', 'notif_event_reminder_body',
            jsonb_build_object('title', r.title, 'minutes', r.minutes),
            'flove://open/event/' || r.event_id::text, 'event_reminder:' || r.event_id::text,
            private.quiet_now(a.user_id, p_now),
            'event_reminder:' || r.event_id::text || ':' || r.occurrence::text || ':' || r.minutes::text || ':' || a.user_id::text,
            v_status, p_now
          )
          on conflict (dedupe_key) do nothing
          returning id into v_outbox;
          if v_outbox is not null and v_status = 'pending' then
            perform private.post_push(v_outbox);
          end if;
          v_outbox := null;
        end loop;
      end if;
    exception when others then
      raise warning 'event reminder skipped for event %: %', r.event_id, sqlerrm;
    end;
  end loop;
end
$$;

select cron.schedule('event-reminders', '*/5 * * * *', $$select private.send_event_reminders()$$);

-- Feed and push -----------------------------------------------------------------------------------------------------
-- `event_created` and `event_updated` push only to the attendees (the trigger below). `event_response` and
-- `event_changed` are feed rows or silent refreshes without a push. The reminder is sent by the job, not the feed.
alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter', 'event'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('event_created', 'notif_event_created_title', 'notif_event_created_body', 'event', true),
  ('event_updated', 'notif_event_updated_title', 'notif_event_updated_body', 'event', true),
  ('event_reminder', 'notif_event_reminder_title', 'notif_event_reminder_body', 'event', true);

-- The outbox trigger: the same as 20261231110000_letters.sql, with the two M13 rules marked below (D-181).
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
        else 'flove://open/home' end
    else 'flove://open/' || v_push.open_target
      || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end
  end;
  v_collapse := case
    when new.type = 'thread_message' and new.subject_id is not null then 'thread:' || new.subject_id::text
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

  for v_recipient in
    select cm.user_id
    from public.couple_members cm
    where cm.couple_id = new.couple_id and cm.left_at is null and cm.user_id is distinct from new.actor_id
      -- M13: a new or changed event is pushed only to the people it is for (D-181)
      and (new.type not in ('event_created', 'event_updated') or private.is_event_attendee(new.subject_id, cm.user_id))
  loop
    v_key := case new.type
      when 'question_answered' then 'question_answered:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      when 'new_day' then 'new_day:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      else new.type || ':' || new.id::text || ':' || v_recipient::text
    end;

    select (n.types ->> new.type)::boolean into v_pref
    from public.notification_prefs n where n.user_id = v_recipient;
    v_status := case when coalesce(v_pref, true) then 'pending' else 'skipped' end;

    insert into public.notification_outbox (
      user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
      silent, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, new.type, v_push.title_key, v_push.body_key, v_args,
      v_link, v_collapse, private.quiet_now(v_recipient, now()), v_key, v_status, now()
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

-- Grants: the app calls the functions only; the helpers and triggers are never called by clients ------------------

revoke execute on function private.event_occurrences(public.events, text, date, date) from public, anon, authenticated;
revoke execute on function private.is_event_attendee(uuid, uuid) from public, anon, authenticated;
revoke execute on function private.check_event_fields(text, text, timestamptz, timestamptz, text, text, text, int[]) from public, anon, authenticated;
revoke execute on function private.sync_auto_events(uuid) from public, anon, authenticated;
revoke execute on function private.events_sync_on_member(), private.events_sync_on_couple(), private.events_sync_on_profile()
  from public, anon, authenticated;
revoke execute on function private.send_event_reminders(timestamptz) from public, anon, authenticated;

revoke execute on function public.create_event(text, text, timestamptz, timestamptz, boolean, text, boolean, text, text, int[]),
  public.update_event(uuid, text, text, timestamptz, timestamptz, boolean, text, boolean, text, text, int[]),
  public.delete_event(uuid), public.set_event_hidden(uuid, boolean), public.respond_event(uuid, text),
  public.set_birthday(date), public.events_between(date, date), public.next_together(), public.event_list(),
  public.get_event(uuid)
  from public, anon;
grant execute on function public.create_event(text, text, timestamptz, timestamptz, boolean, text, boolean, text, text, int[]),
  public.update_event(uuid, text, text, timestamptz, timestamptz, boolean, text, boolean, text, text, int[]),
  public.delete_event(uuid), public.set_event_hidden(uuid, boolean), public.respond_event(uuid, text),
  public.set_birthday(date), public.events_between(date, date), public.next_together(), public.event_list(),
  public.get_event(uuid)
  to authenticated;
