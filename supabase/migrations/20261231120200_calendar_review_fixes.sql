-- Review M13 (docs/reviews/review-M13-2026-12-22.md): the backend side of H1, H2, M1, M3, M7, M8, L4, L5, L7, L8 and
-- Burak's two decisions on reminders for automatic events and on "We'll be together" (decisions D-196 to D-205).
-- The migrations of M13 are deployed, so this one replaces functions; it never edits them.

-- When the schedule of an event was last set: a reminder whose time had passed by then is never sent (L7).
alter table public.events add column armed_at timestamptz not null default now();

-- M1: an all-day event's reminders count back from its local midnight: -540 is 9:00 on the day, 900 is 9:00 the day
-- before.
alter table public.events drop constraint events_reminders_check;
update public.events
set reminders = (
  select coalesce(array_agg(distinct case when m >= 1440 then 900 else -540 end order by case when m >= 1440 then 900 else -540 end), '{}')
  from unnest(reminders) as m
)
where all_day and cardinality(reminders) > 0;
alter table public.events add constraint events_reminders_check
  check (reminders <@ array[-540, 0, 10, 30, 60, 120, 900, 1440] and cardinality(reminders) <= 6);

-- Burak, 2026-12-22: a person's event is "together" exactly when it is for both (dev data only).
update public.events set together = true where not auto and who = 'both';
update public.events set who = 'both' where not auto and together;

-- Burak, 2026-12-22: birthdays and the anniversary remind both of us the day before at 9:00.
update public.events set reminders = '{900}' where auto and reminders = '{}';

-- M7: the job reads only one-off events that have a reminder and are about to happen.
create index events_one_off_reminder_idx on public.events (starts_at)
  where recurrence = 'none' and cardinality(reminders) > 0;

-- L8: the birthday is set through set_birthday only, which checks the range.
revoke update (birthday) on public.profiles from authenticated;

-- The rules of create and update -------------------------------------------------------------------------------------

drop function private.check_event_fields(text, text, timestamptz, timestamptz, text, text, text, int[]);

create function private.check_event_fields(
  p_title text, p_notes text, p_starts_at timestamptz, p_ends_at timestamptz,
  p_kind text, p_recurrence text, p_who text, p_reminders int[], p_all_day boolean, p_together boolean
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
  -- "together" means both of us, and an event for both of us is "together"
  if p_who is null or p_who not in ('me', 'partner', 'both') or (p_who = 'both') <> p_together then
    raise exception 'FLOVE:INVALID:who';
  end if;
  if p_reminders is null or cardinality(p_reminders) > 6
     or not (p_reminders <@ case when p_all_day then array[-540, 900] else array[0, 10, 30, 60, 120, 1440] end) then
    raise exception 'FLOVE:INVALID:reminders';
  end if;
end
$$;

create or replace function public.create_event(
  p_title text, p_notes text, p_starts_at timestamptz, p_ends_at timestamptz,
  p_all_day boolean default false, p_kind text default 'plan', p_together boolean default true,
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
  perform private.check_event_fields(v_title, v_notes, p_starts_at, p_ends_at, p_kind, p_recurrence, p_who, v_reminders,
    coalesce(p_all_day, false), coalesce(p_together, false));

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

-- M3: a moved event re-arms its reminders, and the partner's answer to the old time is taken back.
create or replace function public.update_event(
  p_id uuid, p_title text, p_notes text, p_starts_at timestamptz, p_ends_at timestamptz,
  p_all_day boolean default false, p_kind text default 'plan', p_together boolean default true,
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
  v_moved boolean;
  v_rearm boolean;
  v_reset int := 0;
  v_tz text;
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
  perform private.check_event_fields(v_title, v_notes, p_starts_at, p_ends_at, p_kind, p_recurrence, p_who, v_reminders,
    coalesce(p_all_day, false), coalesce(p_together, false));

  v_moved := v_row.starts_at is distinct from p_starts_at or v_row.all_day is distinct from coalesce(p_all_day, false)
    or v_row.recurrence is distinct from p_recurrence;
  v_rearm := v_moved or not (v_row.reminders <@ v_reminders and v_row.reminders @> v_reminders);

  update public.events
  set title = v_title, notes = v_notes, starts_at = p_starts_at, ends_at = p_ends_at,
      all_day = coalesce(p_all_day, false), kind = p_kind, together = coalesce(p_together, false),
      recurrence = p_recurrence, who = p_who, reminders = v_reminders, updated_at = now(),
      armed_at = case when v_rearm then now() else armed_at end
  where id = p_id;

  if v_rearm then
    select c.timezone into v_tz from public.couples c where c.id = v_couple;
    delete from public.event_reminders_sent s
    where s.event_id = p_id and s.occurrence >= (now() at time zone v_tz)::date;
  end if;
  if v_moved then
    delete from public.event_responses r where r.event_id = p_id and r.user_id <> v_me;
    get diagnostics v_reset = row_count;
  end if;

  perform private.emit(v_couple, v_me, 'event_updated', 'event', p_id,
    jsonb_build_object('title', v_title) || case when v_reset > 0 then '{"reanswer": true}'::jsonb else '{}'::jsonb end);
end
$$;

-- Automatic events -----------------------------------------------------------------------------------------------------

-- As before, with the default reminder on a new row (a re-sync keeps whatever the row has).
create or replace function private.sync_auto_events(p_couple uuid) returns void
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
        false, 'yearly', 'both', '{900}', true, 'birthday:' || r.id::text, r.id
      )
      on conflict (couple_id, auto_key) do update
        set title = excluded.title, starts_at = excluded.starts_at, updated_at = now(),
            armed_at = case when e.starts_at is distinct from excluded.starts_at then now() else e.armed_at end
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
      false, 'yearly', 'both', '{900}', true, 'anniversary'
    )
    on conflict (couple_id, auto_key) do update
      set starts_at = excluded.starts_at, updated_at = now(), armed_at = now()
      where e.starts_at is distinct from excluded.starts_at;
    get diagnostics v_rows = row_count;
    v_changed := v_changed or v_rows > 0;
  end if;

  if v_changed then
    perform private.emit(p_couple, null, 'event_changed', null, null, '{}'::jsonb, true);
  end if;
end
$$;

-- M8: when the couple's time zone changes, all-day events keep their local date; automatic events are synced again.
create or replace function private.events_sync_on_couple() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_rows int := 0;
begin
  if old.timezone is distinct from new.timezone then
    update public.events e
    set starts_at = (e.starts_at at time zone old.timezone)::date::timestamp at time zone new.timezone,
        ends_at = (e.ends_at at time zone old.timezone)::date::timestamp at time zone new.timezone,
        updated_at = now()
    where e.couple_id = new.id and e.all_day and not e.auto;
    get diagnostics v_rows = row_count;
    if v_rows > 0 then
      perform private.emit(new.id, null, 'event_changed', null, null, '{}'::jsonb, true);
    end if;
  end if;
  perform private.sync_auto_events(new.id);
  return null;
end
$$;

drop trigger couples_sync_events on public.couples;
create trigger couples_sync_events after update of together_since, timezone on public.couples
  for each row when (old.together_since is distinct from new.together_since or old.timezone is distinct from new.timezone)
  execute function private.events_sync_on_couple();

-- Reading ----------------------------------------------------------------------------------------------------------------

-- H2, L4, M7: the next "together" event that has not ended (without an end: 2 hours after its start) and that neither
-- of us said No to. One-off events that are over are not expanded; recurring ones are expanded at most 400 days.
drop function public.next_together();
create function public.next_together()
returns table (event_id uuid, title text, kind text, all_day boolean, starts_at timestamptz, ends_at timestamptz)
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
    select e.id, e.title, e.kind, e.all_day, o.starts_at, o.ends_at
    from public.events e
    cross join lateral (select greatest(v_today - 1, (e.starts_at at time zone v_tz)::date) as day) f
    cross join lateral private.event_occurrences(e, v_tz, f.day, f.day + 400) o
    where e.couple_id = v_couple and e.together and not e.hidden
      and (e.recurrence <> 'none' or coalesce(e.ends_at, e.starts_at) >= v_now - interval '1 day')
      and not exists (select 1 from public.event_responses r where r.event_id = e.id and r.status = 'no')
      and (case when e.all_day then o.occurrence >= v_today
                else coalesce(o.ends_at, o.starts_at + interval '2 hours') > v_now end)
    order by o.starts_at, e.id
    limit 1;
end
$$;

-- H1: the detail also gets the next occurrence from today (null when none is left), for links that name no day.
drop function public.get_event(uuid);
create function public.get_event(p_id uuid)
returns table (
  event_id uuid, title text, notes text, kind text, all_day boolean, together boolean, recurrence text, who text,
  reminders int[], auto boolean, person_id uuid, created_by uuid, starts_at timestamptz, ends_at timestamptz,
  hidden boolean, my_response text, partner_response text, next_occurrence date, next_starts_at timestamptz,
  next_ends_at timestamptz
)
language plpgsql stable security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_tz text;
  v_today date;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select c.timezone into v_tz from public.couples c where c.id = v_couple;
  v_today := (now() at time zone v_tz)::date;

  return query
    select e.id, e.title, e.notes, e.kind, e.all_day, e.together, e.recurrence, e.who, e.reminders, e.auto, e.person_id,
           e.created_by, e.starts_at, e.ends_at, e.hidden,
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id = v_me),
           (select r.status from public.event_responses r where r.event_id = e.id and r.user_id is distinct from v_me),
           n.occurrence, n.starts_at, n.ends_at
    from public.events e
    cross join lateral (select greatest(v_today, (e.starts_at at time zone v_tz)::date) as day) f
    left join lateral (
      select o.occurrence, o.starts_at, o.ends_at
      from private.event_occurrences(e, v_tz, f.day, f.day + 400) o
      order by o.occurrence
      limit 1
    ) n on true
    where e.id = p_id and e.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
end
$$;

-- Reminders -------------------------------------------------------------------------------------------------------------

-- M1: an all-day reminder counts from the local midnight and is due for three hours; a timed one from its time until
-- five minutes after the start. L7: never one whose time had passed when the event was scheduled; the title says how
-- far ahead it is. M7: events without reminders and one-off events far from now are not expanded. H1: the link names
-- the day. M3: the push's dedupe key holds the start, so a moved event can remind again.
create or replace function private.send_event_reminders(p_now timestamptz default now()) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  r record;
  a record;
  v_rows int;
  v_outbox uuid;
  v_status text;
  v_title_key text;
  v_args jsonb;
begin
  for r in
    select ev.id as event_id, ev.title, ev.kind, ev.person_id, ev.who, ev.created_by, ev.couple_id, o.occurrence,
           o.starts_at, m.minutes
    from public.events ev
    join public.couples cp on cp.id = ev.couple_id and cp.status = 'active'
    cross join lateral private.event_occurrences(
      ev, cp.timezone, (p_now at time zone cp.timezone)::date - 1, (p_now at time zone cp.timezone)::date + 2) o
    cross join lateral unnest(ev.reminders) as m(minutes)
    cross join lateral (
      select case when ev.all_day
        then (o.occurrence::timestamp - make_interval(mins => m.minutes)) at time zone cp.timezone
        else o.starts_at - make_interval(mins => m.minutes) end as at
    ) due
    where not ev.hidden and cardinality(ev.reminders) > 0
      and (ev.recurrence <> 'none' or ev.starts_at between p_now - interval '1 day' and p_now + interval '2 days')
      and due.at <= p_now
      and p_now < case when ev.all_day then due.at + interval '3 hours' else o.starts_at + interval '5 minutes' end
      and due.at >= ev.armed_at
  loop
    begin
      insert into public.event_reminders_sent (event_id, occurrence, minutes)
      values (r.event_id, r.occurrence, r.minutes)
      on conflict do nothing;
      get diagnostics v_rows = row_count;

      if v_rows > 0 then
        v_title_key := 'notif_event_reminder_' || case r.minutes
          when 0 then 'now' when 10 then '10m' when 30 then '30m' when 60 then '1h' when 120 then '2h'
          when -540 then 'today' else 'tomorrow' end || '_title';
        for a in
          select cm.user_id, np.types as types
          from public.couple_members cm
          left join public.notification_prefs np on np.user_id = cm.user_id
          where cm.couple_id = r.couple_id and cm.left_at is null
            and ((r.who in ('me', 'both') and cm.user_id = r.created_by)
              or (r.who in ('partner', 'both') and cm.user_id is distinct from r.created_by))
        loop
          v_status := case when coalesce((a.types ->> 'event_reminder')::boolean, true) then 'pending' else 'skipped' end;
          -- L5: a birthday carries the person's name as it is now; the app words birthdays and the anniversary itself
          v_args := jsonb_build_object('title', r.title, 'minutes', r.minutes);
          if r.kind = 'birthday' and r.person_id is not null then
            v_args := v_args || jsonb_build_object(
              'kind', 'birthday',
              'title', coalesce((select p.display_name from public.profiles p where p.id = r.person_id), r.title),
              'own', (r.person_id = a.user_id)::text);
          elsif r.kind = 'anniversary' then
            v_args := v_args || jsonb_build_object('kind', 'anniversary');
          end if;
          insert into public.notification_outbox (
            user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
            silent, dedupe_key, status, next_attempt_at
          ) values (
            a.user_id, null, 'event_reminder', v_title_key, 'notif_event_reminder_body', v_args,
            'flove://open/event/' || r.event_id::text || '/' || r.occurrence::text, 'event_reminder:' || r.event_id::text,
            private.quiet_now(a.user_id, p_now),
            'event_reminder:' || r.event_id::text || ':' || r.occurrence::text || ':' || r.minutes::text || ':'
              || extract(epoch from r.starts_at)::bigint::text || ':' || a.user_id::text,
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

-- Push ------------------------------------------------------------------------------------------------------------------

-- The outbox trigger of 20261231120000_calendar.sql with one rule added (M3, marked below).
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
  -- M3 (review M13): a moved event whose answer was taken back asks for a new one
  v_body_key := case when new.type = 'event_updated' and new.payload ? 'reanswer'
    then 'notif_event_updated_reanswer_body' else v_push.body_key end;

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
      v_recipient, new.id, new.type, v_push.title_key, v_body_key, v_args,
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

-- Grants -------------------------------------------------------------------------------------------------------------------

revoke execute on function private.check_event_fields(text, text, timestamptz, timestamptz, text, text, text, int[], boolean, boolean)
  from public, anon, authenticated;
revoke execute on function public.next_together(), public.get_event(uuid) from public, anon;
grant execute on function public.next_together(), public.get_event(uuid) to authenticated;
