-- M07 review fixes (docs/reviews/review-M07-2026-12-17.md): H1, M3, M5, L1, L2, L6, L8, L10.
-- Forward-only: 20261222100000_push_notifications.sql is already on flove-dev and stays as it is.
-- Decisions: D-80 (retry limits and expiry).

-- H1: a row is posted at most six times (the first post plus the five backoff steps of push.ts), and it expires six
-- hours after it was created. Every post counts, also when Vault is not set up yet, so a broken setup cannot keep a
-- row posted forever. Expired rows are never sent later, so a fixed setup does not flood the phones with old pushes.
alter table public.notification_outbox add column posts int not null default 0 check (posts >= 0);

-- L8: the feed cleanup cascades into the outbox by feed_event_id.
create index notification_outbox_feed_event_idx on public.notification_outbox (feed_event_id);

create or replace function private.post_push(p_outbox uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_url text;
  v_secret text;
begin
  update public.notification_outbox set posts = posts + 1 where id = p_outbox;

  select ds.decrypted_secret into v_url from vault.decrypted_secrets ds where ds.name = 'project_url';
  select ds.decrypted_secret into v_secret from vault.decrypted_secrets ds where ds.name = 'push_hook_secret';
  if v_url is null or v_secret is null then
    return;
  end if;
  perform net.http_post(
    url := v_url || '/functions/v1/send-push',
    body := jsonb_build_object('outbox_id', p_outbox),
    headers := jsonb_build_object('Content-Type', 'application/json', 'x-flove-hook', v_secret),
    timeout_milliseconds := 5000
  );
end
$$;

-- Every minute. In this order: a claim that died (no update for 5 minutes) counts as one failed try and follows the
-- same backoff, and it gives up after the last step; pending and failed rows older than six hours expire; due rows
-- with posts left are posted again (at most six posts per row).
create or replace function private.push_retry() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid;
begin
  update public.notification_outbox o
  set status = 'failed',
      attempts = o.attempts + 1,
      last_error = 'STUCK',
      next_attempt_at = case when o.attempts + 1 <= 5
        then now() + make_interval(secs => (array[60, 120, 300, 900, 3600])[o.attempts + 1]) end,
      updated_at = now()
  where o.status = 'sending' and o.updated_at < now() - interval '5 minutes';

  update public.notification_outbox
  set status = 'skipped', last_error = 'EXPIRED', next_attempt_at = null, updated_at = now()
  where status in ('pending', 'failed') and created_at < now() - interval '6 hours';

  for v_id in
    select o.id from public.notification_outbox o
    where o.status = 'pending' and o.posts < 6 and o.created_at < now() - interval '30 seconds'
    order by o.created_at limit 200
  loop
    perform private.post_push(v_id);
  end loop;

  for v_id in
    select o.id from public.notification_outbox o
    where o.status = 'failed' and o.next_attempt_at <= now() and o.posts < 6
    order by o.next_attempt_at limit 200
  loop
    perform private.post_push(v_id);
  end loop;
end
$$;

-- L6: one place that creates a couple's set for a day (the rules of get_today_set). Returns the set id.
create function private.ensure_daily_set(p_couple uuid, p_day date) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_set uuid;
begin
  insert into public.daily_sets (couple_id, day) values (p_couple, p_day)
  on conflict (couple_id, day) do nothing
  returning id into v_set;
  if v_set is not null then
    perform private.fill_daily_set(p_couple, v_set, public.is_premium(p_couple));
  else
    select s.id into v_set from public.daily_sets s where s.couple_id = p_couple and s.day = p_day;
  end if;
  return v_set;
end
$$;
revoke execute on function private.ensure_daily_set(uuid, date) from public, anon, authenticated;

create or replace function public.get_today_set() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_set uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_set := private.ensure_daily_set(v_couple, private.couple_day_at(v_couple, now()));
  return private.daily_set_json(v_set, v_me);
end
$$;

-- M5: one broken couple (for example an empty question bank) must not stop the other couples' sets and pushes.
-- L6: the set rules are in private.ensure_daily_set.
create or replace function private.daily_new_day_tick() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  c record;
  v_day date;
  v_start timestamptz;
  v_set uuid;
begin
  for c in select cp.id, cp.timezone, cp.day_start from public.couples cp where cp.status = 'active' loop
    begin
      v_day := private.couple_day_at(c.id, now());
      v_start := (v_day::timestamp + make_interval(mins => c.day_start)) at time zone c.timezone;
      if v_start <= now() and v_start >= now() - interval '30 minutes' then
        v_set := private.ensure_daily_set(c.id, v_day);
        if not exists (
          select 1 from public.feed_events e where e.couple_id = c.id and e.type = 'new_day' and e.day = v_day
        ) then
          perform private.emit(c.id, null, 'new_day', null, null, '{}'::jsonb, true);
        end if;
      end if;
    exception when others then
      raise warning 'daily tick skipped couple %: %', c.id, sqlerrm;
    end;
  end loop;
end
$$;

-- M3: a thread message pushes to the thread's own screen when the subject is a question. Other subjects (rituals,
-- games, letters, memories) open Home until their screens exist (M09 and later).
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
        else 'flove://open/home' end
    else 'flove://open/' || v_push.open_target
      || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end
  end;
  v_collapse := case
    when new.type = 'thread_message' and new.subject_id is not null then 'thread:' || new.subject_id::text
    else new.type end;

  for v_recipient in
    select cm.user_id
    from public.couple_members cm
    where cm.couple_id = new.couple_id and cm.left_at is null and cm.user_id is distinct from new.actor_id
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
      v_recipient, new.id, new.type, v_push.title_key, v_push.body_key,
      case when new.actor_id is null then '{}'::jsonb
           else jsonb_build_object('name', coalesce(v_actor_name, '')) end,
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

-- L1: one test push per 10 seconds per account.
create or replace function public.send_test_push() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_devices int;
  v_id uuid;
begin
  if exists (
    select 1 from public.notification_outbox o
    where o.user_id = v_me and o.kind = 'test' and o.created_at > now() - interval '10 seconds'
  ) then
    raise exception 'FLOVE:RATE_LIMITED';
  end if;
  select count(*)::int into v_devices from public.push_tokens where user_id = v_me;
  insert into public.notification_outbox (
    user_id, kind, title_key, body_key, body_args, open_link, collapse_key, dedupe_key, status, next_attempt_at
  ) values (
    v_me, 'test', 'notif_test_title', 'notif_test_body', '{}'::jsonb, 'flove://open/home', 'test',
    'test:' || gen_random_uuid()::text, 'pending', now()
  )
  returning id into v_id;
  perform private.post_push(v_id);
  return jsonb_build_object('devices', v_devices);
end
$$;

-- L2: a token that moves to another account is reassigned on purpose (a phone that signs in as someone else).
comment on function public.register_push_token(text, text) is
  'Moves the token to the caller when another account had it: one phone, one account at a time (review M07 L2).';

-- L10: testers on the dev project can emit today's "New questions are here" push without waiting for the day start.
-- Returns emitted = false when today already had one (the same rule as the daily job).
create function public.dev_new_day_now() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid;
  v_day date;
begin
  perform private.require_tester();
  v_couple := private.my_couple_id();
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_day := private.couple_day_at(v_couple, now());
  perform private.ensure_daily_set(v_couple, v_day);
  if exists (
    select 1 from public.feed_events e where e.couple_id = v_couple and e.type = 'new_day' and e.day = v_day
  ) then
    return jsonb_build_object('emitted', false);
  end if;
  perform private.emit(v_couple, null, 'new_day', null, null, '{}'::jsonb, true);
  return jsonb_build_object('emitted', true);
end
$$;
revoke execute on function public.dev_new_day_now() from public, anon;
grant execute on function public.dev_new_day_now() to authenticated;
