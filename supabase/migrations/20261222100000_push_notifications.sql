-- M07: push notifications (docs/design/09-notifications.md, 02-backend.md 4.4, 6, 7).
-- Every feed event whose type pushes gets one outbox row per recipient. The trigger posts the row to the send-push
-- Edge Function through pg_net right away; pg_cron retries what failed and runs the daily "new questions" push.
-- Forward-only. Secrets (project URL, hook secret) live in Vault and are added by hand (docs/setup/before-you-start.md F).

create extension if not exists supabase_vault;

-- Tokens, preferences and the outbox ----------------------------------------------------------------------------------

create table public.push_tokens (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles (id) on delete cascade,
  token text not null unique check (char_length(token) between 10 and 4096),
  device_label text not null default '' check (char_length(device_label) <= 60),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index push_tokens_user_idx on public.push_tokens (user_id);

-- types: per push type on/off (a missing key means on). quiet_start/quiet_end: minutes after midnight in the
-- recipient's profile time zone. ritual_reminder: minutes (used from M09).
create table public.notification_prefs (
  user_id uuid primary key references public.profiles (id) on delete cascade,
  types jsonb not null default '{}'::jsonb check (jsonb_typeof(types) = 'object'),
  quiet_start int check (quiet_start between 0 and 1439),
  quiet_end int check (quiet_end between 0 and 1439),
  ritual_reminder int check (ritual_reminder between 0 and 1439),
  updated_at timestamptz not null default now(),
  check ((quiet_start is null) = (quiet_end is null))
);

create table public.notification_outbox (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles (id) on delete cascade,
  feed_event_id uuid references public.feed_events (id) on delete cascade,
  kind text not null check (char_length(kind) between 1 and 60),
  title_key text not null,
  body_key text not null,
  body_args jsonb not null default '{}'::jsonb check (jsonb_typeof(body_args) = 'object'),
  open_link text,
  collapse_key text,
  silent boolean not null default false,
  dedupe_key text not null unique,
  status text not null default 'pending' check (status in ('pending', 'sending', 'sent', 'skipped', 'failed')),
  attempts int not null default 0,
  next_attempt_at timestamptz,
  last_error text,
  sent_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index notification_outbox_due_idx on public.notification_outbox (status, next_attempt_at);
create index notification_outbox_created_idx on public.notification_outbox (created_at);

alter table public.push_tokens enable row level security;
alter table public.notification_prefs enable row level security;
alter table public.notification_outbox enable row level security;

-- Clients read their own token count and preferences; every write goes through the RPCs below. The outbox has no
-- client access at all (only the service role used by send-push).
revoke all on public.push_tokens, public.notification_prefs, public.notification_outbox from anon, authenticated;
grant select on public.push_tokens, public.notification_prefs to authenticated;

create policy push_tokens_select_own on public.push_tokens for select to authenticated
  using (user_id = (select auth.uid()));
create policy notification_prefs_select_own on public.notification_prefs for select to authenticated
  using (user_id = (select auth.uid()));

-- Which feed types push ----------------------------------------------------------------------------------------------

create table private.push_types (
  type text primary key,
  title_key text not null,
  body_key text not null,
  open_target text not null check (open_target in ('home', 'questions', 'question', 'premium')),
  with_subject boolean not null default false
);
alter table private.push_types enable row level security;
revoke all on private.push_types from public, anon, authenticated;

insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('paired', 'notif_paired_title', 'notif_paired_body', 'home', false),
  ('question_answered', 'notif_question_answered_title', 'notif_question_answered_body', 'question', true),
  ('questions_completed', 'notif_questions_completed_title', 'notif_questions_completed_body', 'questions', false),
  ('thread_message', 'notif_thread_message_title', 'notif_thread_message_body', 'question', true),
  ('new_day', 'notif_new_day_title', 'notif_new_day_body', 'questions', false),
  ('premium_changed', 'notif_premium_changed_title', 'notif_premium_changed_body', 'premium', false);

-- Helpers -------------------------------------------------------------------------------------------------------------

-- True when `p_at` falls into the recipient's quiet hours (the window may wrap past midnight).
create function private.quiet_now(p_user uuid, p_at timestamptz) returns boolean
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_start int;
  v_end int;
  v_zone text;
  v_minute int;
begin
  select n.quiet_start, n.quiet_end into v_start, v_end
  from public.notification_prefs n where n.user_id = p_user;
  if v_start is null or v_end is null or v_start = v_end then
    return false;
  end if;
  select coalesce(p.timezone, 'UTC') into v_zone from public.profiles p where p.id = p_user;
  v_minute := extract(hour from (p_at at time zone v_zone))::int * 60
            + extract(minute from (p_at at time zone v_zone))::int;
  if v_start < v_end then
    return v_minute >= v_start and v_minute < v_end;
  end if;
  return v_minute >= v_start or v_minute < v_end;
end
$$;

-- Posts one outbox row to send-push. Does nothing until Vault holds the project URL and the hook secret, so a fresh
-- database (tests, a project before setup) keeps its rows pending and the retry job posts them later.
create function private.post_push(p_outbox uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_url text;
  v_secret text;
begin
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

-- The trigger ---------------------------------------------------------------------------------------------------------

-- One outbox row per recipient (every active partner except the actor). Off types become `skipped` rows so the
-- history shows what was not sent. Dedupe: one question_answered and one new_day push per couple day and recipient.
create function private.enqueue_push() returns trigger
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
  v_link := 'flove://open/' || v_push.open_target
    || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end;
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

create trigger feed_events_push
  after insert on public.feed_events
  for each row execute function private.enqueue_push();

-- Retry and the daily job ---------------------------------------------------------------------------------------------

-- Every minute: a claim that died (no update for 5 minutes) becomes failed, rows that were never picked up are posted
-- again, and failed rows whose backoff has passed are posted. send-push claims a row atomically, so a double post is
-- harmless.
create function private.push_retry() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid;
begin
  update public.notification_outbox
  set status = 'failed', next_attempt_at = now(), updated_at = now()
  where status = 'sending' and updated_at < now() - interval '5 minutes';

  for v_id in
    select o.id from public.notification_outbox o
    where o.status = 'pending' and o.created_at < now() - interval '30 seconds'
    order by o.created_at limit 200
  loop
    perform private.post_push(v_id);
  end loop;

  for v_id in
    select o.id from public.notification_outbox o
    where o.status = 'failed' and o.next_attempt_at <= now()
    order by o.next_attempt_at limit 200
  loop
    perform private.post_push(v_id);
  end loop;
end
$$;

-- Every 15 minutes: for each active couple whose day started in the last 30 minutes, create today's set (the same
-- rules as get_today_set) and emit one silent `new_day` event, which pushes "New questions are here" to both partners.
create function private.daily_new_day_tick() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  c record;
  v_day date;
  v_start timestamptz;
  v_set uuid;
begin
  for c in select cp.id, cp.timezone, cp.day_start from public.couples cp where cp.status = 'active' loop
    v_day := private.couple_day_at(c.id, now());
    v_start := (v_day::timestamp + make_interval(mins => c.day_start)) at time zone c.timezone;
    continue when v_start > now() or v_start < now() - interval '30 minutes';

    insert into public.daily_sets (couple_id, day) values (c.id, v_day)
    on conflict (couple_id, day) do nothing
    returning id into v_set;
    if v_set is not null then
      perform private.fill_daily_set(c.id, v_set, public.is_premium(c.id));
    end if;

    if not exists (
      select 1 from public.feed_events e where e.couple_id = c.id and e.type = 'new_day' and e.day = v_day
    ) then
      perform private.emit(c.id, null, 'new_day', null, null, '{}'::jsonb, true);
    end if;
  end loop;
end
$$;

-- Nightly: outbox rows after 30 days, feed events after 400 days (docs/design/02-backend.md 4.4), expired invites.
create function private.cleanup() returns void
language plpgsql security definer set search_path = ''
as $$
begin
  delete from public.notification_outbox where created_at < now() - interval '30 days';
  delete from public.feed_events where created_at < now() - interval '400 days';
  delete from public.pair_invites where expires_at < now() - interval '7 days';
end
$$;

revoke execute on function private.quiet_now(uuid, timestamptz), private.post_push(uuid), private.enqueue_push(),
  private.push_retry(), private.daily_new_day_tick(), private.cleanup()
  from public, anon, authenticated;

-- Public functions ----------------------------------------------------------------------------------------------------

create function public.register_push_token(p_token text, p_label text default '') returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  if p_token is null or char_length(p_token) not between 10 and 4096 then
    raise exception 'FLOVE:INVALID:token';
  end if;
  -- a token that moves to another account (sign-out on one phone, sign-in on another) is reassigned
  insert into public.push_tokens (user_id, token, device_label)
  values (v_me, p_token, left(coalesce(p_label, ''), 60))
  on conflict (token) do update
    set user_id = excluded.user_id, device_label = excluded.device_label, updated_at = now();
end
$$;

create function public.unregister_push_token(p_token text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  delete from public.push_tokens where user_id = v_me and token = p_token;
end
$$;

create function public.get_notification_prefs() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  return (
    select jsonb_build_object(
      'types', coalesce(n.types, '{}'::jsonb),
      'quiet_start', n.quiet_start,
      'quiet_end', n.quiet_end,
      'ritual_reminder', n.ritual_reminder)
    from (select 1) x
    left join public.notification_prefs n on n.user_id = v_me
  );
end
$$;

-- Replaces all preferences of the caller. `p_types` holds only the push types the caller turned off or on.
create function public.set_notification_prefs(
  p_types jsonb,
  p_quiet_start int default null,
  p_quiet_end int default null,
  p_ritual_reminder int default null
) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  p_types := coalesce(p_types, '{}'::jsonb);
  if jsonb_typeof(p_types) <> 'object' then
    raise exception 'FLOVE:INVALID:types';
  end if;
  if exists (select 1 from jsonb_each(p_types) e where e.key not in (select pt.type from private.push_types pt)) then
    raise exception 'FLOVE:INVALID:types';
  end if;
  if exists (select 1 from jsonb_each(p_types) e where jsonb_typeof(e.value) <> 'boolean') then
    raise exception 'FLOVE:INVALID:types';
  end if;
  if (p_quiet_start is null) <> (p_quiet_end is null)
     or p_quiet_start not between 0 and 1439 and p_quiet_start is not null
     or p_quiet_end not between 0 and 1439 and p_quiet_end is not null
     or p_ritual_reminder not between 0 and 1439 and p_ritual_reminder is not null then
    raise exception 'FLOVE:INVALID:time';
  end if;

  insert into public.notification_prefs (user_id, types, quiet_start, quiet_end, ritual_reminder, updated_at)
  values (v_me, p_types, p_quiet_start, p_quiet_end, p_ritual_reminder, now())
  on conflict (user_id) do update
    set types = excluded.types, quiet_start = excluded.quiet_start, quiet_end = excluded.quiet_end,
        ritual_reminder = excluded.ritual_reminder, updated_at = now();
  return public.get_notification_prefs();
end
$$;

-- "Send me a test push": a row for each of the caller's own devices. Returns how many devices are registered.
create function public.send_test_push() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_devices int;
  v_id uuid;
begin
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

revoke execute on function public.register_push_token(text, text), public.unregister_push_token(text),
  public.get_notification_prefs(), public.set_notification_prefs(jsonb, int, int, int), public.send_test_push()
  from public, anon;
grant execute on function public.register_push_token(text, text), public.unregister_push_token(text),
  public.get_notification_prefs(), public.set_notification_prefs(jsonb, int, int, int), public.send_test_push()
  to authenticated;

-- Schedules (pg_cron upserts by job name, so re-running this migration is harmless) -------------------------------

select cron.schedule('push-retry', '* * * * *', $$select private.push_retry()$$);
select cron.schedule('daily-sets-and-new-day-push', '*/15 * * * *', $$select private.daily_new_day_tick()$$);
select cron.schedule('cleanup', '0 3 * * *', $$select private.cleanup()$$);
