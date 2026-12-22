-- M13 follow-up of 2026-12-22 (Burak's phone test and decisions): reminders in quiet hours are shown without sound
-- instead of being lost, and a "Just me" event reaches the partner as a push and a feed row that says whose it is.

-- Quiet is not silent (D-207) ------------------------------------------------------------------------------------------

-- `silent` is a refresh signal the app never shows. `quiet` is shown, without sound or banner.
alter table public.notification_outbox add column quiet boolean not null default false;

-- The reminder job of 20261231120200 with one change: quiet hours set `quiet`, not `silent`.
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
            silent, quiet, dedupe_key, status, next_attempt_at
          ) values (
            a.user_id, null, 'event_reminder', v_title_key, 'notif_event_reminder_body', v_args,
            'flove://open/event/' || r.event_id::text || '/' || r.occurrence::text, 'event_reminder:' || r.event_id::text,
            false, private.quiet_now(a.user_id, p_now),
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

-- "Just me" events (D-206) ---------------------------------------------------------------------------------------------

-- The feed row of a "Just me" event carries `just_me`, so the partner's phone words it as the creator's own plan.
create function private.mark_just_me() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  if exists (select 1 from public.events ev where ev.id = new.subject_id and ev.who = 'me') then
    new.payload := coalesce(new.payload, '{}'::jsonb) || jsonb_build_object('just_me', true);
  end if;
  return new;
end
$$;

revoke execute on function private.mark_just_me() from public, anon, authenticated;

create trigger feed_events_mark_just_me
  before insert on public.feed_events
  for each row when (new.type in ('event_created', 'event_updated'))
  execute function private.mark_just_me();

-- The outbox trigger of 20261231120200 with the rule for "Just me" events.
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
    if new.type = 'event_created' and v_just_me and not private.is_event_attendee(new.subject_id, v_recipient) then
      v_title_key := 'notif_event_added_title';
    end if;

    insert into public.notification_outbox (
      user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
      silent, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, new.type, v_title_key, v_body_key, v_args,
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
