-- M09: tonight's ritual (mood, day rating, one line), appreciations and nudges (docs/design/02-backend.md §4.5,
-- docs/design/05-feed.md, docs/plan/M09-tonight-and-rituals.md).
-- Reveal rule: a partner's rating (and its line) is readable only once I have rated that couple day.
-- Writes go through the functions below only; the tables have select policies and no write grants.

-- Tables -------------------------------------------------------------------------------------------------------------

create table public.moods (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  mood text not null check (mood in ('happy', 'sad', 'stressed', 'tired', 'excited', 'calm', 'anxious', 'loved',
                                     'miss_you', 'cant_sleep', 'bad_day', 'need_boost')),
  note text check (char_length(note) <= 280),
  created_at timestamptz not null default now()
);
create index moods_user_created on public.moods (couple_id, user_id, created_at desc);

create table public.day_ratings (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  day date not null,
  rating int not null check (rating between 1 and 5),
  line text check (char_length(line) <= 280),
  mood text check (mood is null or mood in ('happy', 'sad', 'stressed', 'tired', 'excited', 'calm', 'anxious', 'loved',
                                            'miss_you', 'cant_sleep', 'bad_day', 'need_boost')),
  created_at timestamptz not null default now(),
  unique (couple_id, user_id, day)
);

create table public.appreciations (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  from_user uuid not null references public.profiles (id) on delete cascade,
  to_user uuid not null references public.profiles (id) on delete cascade,
  body text not null check (char_length(body) between 1 and 280),
  day date not null,
  hearted_at timestamptz,
  created_at timestamptz not null default now(),
  check (from_user <> to_user)
);
create index appreciations_couple_created on public.appreciations (couple_id, created_at desc);

create table public.nudges (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  from_user uuid not null references public.profiles (id) on delete cascade,
  day date not null,
  created_at timestamptz not null default now()
);
create index nudges_from_created on public.nudges (couple_id, from_user, created_at desc);

-- RLS ----------------------------------------------------------------------------------------------------------------

alter table public.moods enable row level security;
alter table public.day_ratings enable row level security;
alter table public.appreciations enable row level security;
alter table public.nudges enable row level security;

revoke all on public.moods, public.day_ratings, public.appreciations, public.nudges from anon, authenticated;
grant select on public.moods, public.day_ratings, public.appreciations, public.nudges to authenticated;

create policy moods_select on public.moods for select to authenticated
  using (couple_id = (select private.my_couple_id()));

-- Did the caller rate this couple day? A definer function, so the policy does not query day_ratings under its own policy.
create function private.has_rated_day(couple uuid, day_key date) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.day_ratings d
    where d.couple_id = couple and d.day = day_key and d.user_id = auth.uid()
  )
$$;
revoke execute on function private.has_rated_day(uuid, date) from public, anon;
grant execute on function private.has_rated_day(uuid, date) to authenticated;

-- My own rating always; my partner's only once I rated the same couple day (the reveal rule).
create policy day_ratings_select on public.day_ratings for select to authenticated
  using (
    couple_id = (select private.my_couple_id())
    and (user_id = (select auth.uid()) or private.has_rated_day(couple_id, day))
  );

create policy appreciations_select on public.appreciations for select to authenticated
  using (couple_id = (select private.my_couple_id()));

create policy nudges_select on public.nudges for select to authenticated
  using (couple_id = (select private.my_couple_id()));

-- Push types and the feed --------------------------------------------------------------------------------------------

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight'));

insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('mood_set', 'notif_mood_set_title', 'notif_mood_set_body', 'home', false),
  ('day_rated', 'notif_day_rated_title', 'notif_day_rated_body', 'tonight', false),
  ('appreciation_sent', 'notif_appreciation_sent_title', 'notif_appreciation_sent_body', 'home', false),
  ('nudge_sent', 'notif_nudge_sent_title', 'notif_nudge_sent_body', 'home', false);

-- Functions ----------------------------------------------------------------------------------------------------------

create function public.set_mood(p_mood text, p_note text default null) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_id uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_mood is null or p_mood not in ('happy', 'sad', 'stressed', 'tired', 'excited', 'calm', 'anxious', 'loved',
                                      'miss_you', 'cant_sleep', 'bad_day', 'need_boost') then
    raise exception 'FLOVE:INVALID:mood';
  end if;
  if char_length(p_note) > 280 then
    raise exception 'FLOVE:INVALID:note';
  end if;
  insert into public.moods (couple_id, user_id, mood, note)
  values (v_couple, v_me, p_mood, nullif(btrim(p_note), ''))
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'mood_set', 'mood', v_id, jsonb_build_object('mood', p_mood));
  return v_id;
end
$$;

-- Rates the couple day. One rating per user per day: while the partner has not rated, my rating can change; once
-- the partner rated, mine is locked (FLOVE:CONFLICT). A mood given here is also stored as a mood.
create function public.rate_day(p_rating int, p_line text default null, p_mood text default null) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_day date;
  v_line text := nullif(btrim(p_line), '');
  v_mine public.day_ratings;
  v_theirs public.day_ratings;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_rating is null or p_rating not between 1 and 5 then
    raise exception 'FLOVE:INVALID:rating';
  end if;
  if char_length(v_line) > 280 then
    raise exception 'FLOVE:INVALID:line';
  end if;
  v_day := private.couple_day_at(v_couple, now());
  v_partner := private.partner_id(v_couple);
  select * into v_mine from public.day_ratings where couple_id = v_couple and user_id = v_me and day = v_day;
  select * into v_theirs from public.day_ratings where couple_id = v_couple and user_id = v_partner and day = v_day;

  if v_mine.id is not null and v_theirs.id is not null then
    raise exception 'FLOVE:CONFLICT';
  end if;
  -- a mood is recorded (and pushed) when it is given for the first time or changed
  if p_mood is not null and v_mine.mood is distinct from p_mood then
    perform public.set_mood(p_mood, null);
  end if;

  if v_mine.id is null then
    insert into public.day_ratings (couple_id, user_id, day, rating, line, mood)
    values (v_couple, v_me, v_day, p_rating, v_line, p_mood);
    perform private.emit(v_couple, v_me, 'day_rated', null, null, '{}'::jsonb);
    if v_theirs.id is not null then
      perform private.emit(v_couple, v_me, 'ritual_completed', null, null, '{}'::jsonb);
    end if;
  else
    update public.day_ratings set rating = p_rating, line = v_line, mood = p_mood where id = v_mine.id;
  end if;
  return public.tonight_state();
end
$$;

-- Everything the Tonight screen and the Home cards need, with the reveal rule applied.
create function public.tonight_state() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_day date;
  v_mine public.day_ratings;
  v_theirs public.day_ratings;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_partner := private.partner_id(v_couple);
  v_day := private.couple_day_at(v_couple, now());
  select * into v_mine from public.day_ratings where couple_id = v_couple and user_id = v_me and day = v_day;
  select * into v_theirs from public.day_ratings where couple_id = v_couple and user_id = v_partner and day = v_day;
  return jsonb_build_object(
    'day', v_day,
    'my_rating', case when v_mine.id is null then null
                 else jsonb_build_object('rating', v_mine.rating, 'line', v_mine.line, 'mood', v_mine.mood) end,
    'partner_rated', v_theirs.id is not null,
    'partner_rated_at', v_theirs.created_at,
    'partner_rating', case when v_mine.id is not null and v_theirs.id is not null
                      then jsonb_build_object('rating', v_theirs.rating, 'line', v_theirs.line) else null end,
    'my_mood', (select jsonb_build_object('mood', m.mood, 'created_at', m.created_at)
                from public.moods m where m.couple_id = v_couple and m.user_id = v_me
                order by m.created_at desc limit 1),
    'partner_mood', (select jsonb_build_object('mood', m.mood, 'created_at', m.created_at)
                     from public.moods m where m.couple_id = v_couple and m.user_id = v_partner
                     order by m.created_at desc limit 1)
  );
end
$$;

-- Appreciations: free accounts get five per couple day, premium couples have no limit.
create function public.send_appreciation(p_body text) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_day date;
  v_body text := btrim(p_body);
  v_count int;
  v_id uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if char_length(v_body) not between 1 and 280 then
    raise exception 'FLOVE:INVALID:body';
  end if;
  v_day := private.couple_day_at(v_couple, now());
  if not public.is_premium(v_couple) then
    select count(*)::int into v_count from public.appreciations
    where couple_id = v_couple and from_user = v_me and day = v_day;
    if v_count >= 5 then
      raise exception 'FLOVE:LIMIT_REACHED:appreciations';
    end if;
  end if;
  v_partner := private.partner_id(v_couple);
  insert into public.appreciations (couple_id, from_user, to_user, body, day)
  values (v_couple, v_me, v_partner, v_body, v_day)
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'appreciation_sent', 'appreciation', v_id, '{}'::jsonb);
  return v_id;
end
$$;

-- Only the recipient can heart an appreciation, once. Returns false when it was hearted already.
create function public.heart_appreciation(p_id uuid) returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.appreciations;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select * into v_row from public.appreciations where id = p_id and couple_id = v_couple;
  if v_row.id is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.to_user <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if v_row.hearted_at is not null then
    return false;
  end if;
  update public.appreciations set hearted_at = now() where id = v_row.id;
  perform private.emit(v_couple, v_me, 'appreciation_hearted', 'appreciation', v_row.id, '{}'::jsonb);
  return true;
end
$$;

-- "Thinking of you": 20 a couple day per user, at least 30 seconds apart.
create function public.send_nudge() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_day date;
  v_last timestamptz;
  v_count int;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_day := private.couple_day_at(v_couple, now());
  select max(n.created_at) into v_last from public.nudges n where n.couple_id = v_couple and n.from_user = v_me;
  if v_last is not null and now() - v_last < interval '30 seconds' then
    raise exception 'FLOVE:LIMIT_REACHED:nudge_pace';
  end if;
  select count(*)::int into v_count from public.nudges n
  where n.couple_id = v_couple and n.from_user = v_me and n.day = v_day;
  if v_count >= 20 then
    raise exception 'FLOVE:LIMIT_REACHED:nudges';
  end if;
  insert into public.nudges (couple_id, from_user, day) values (v_couple, v_me, v_day);
  perform private.emit(v_couple, v_me, 'nudge_sent', null, null, '{}'::jsonb);
  return jsonb_build_object('sent_today', v_count + 1, 'limit', 20);
end
$$;

-- Ritual reminder ----------------------------------------------------------------------------------------------------

-- Runs every 15 minutes. A user whose reminder time falls in the window that starts now, who has not rated the couple
-- day yet, gets one `ritual_reminder` push (outbox only, no feed row). The dedupe key keeps it to one per day.
create function private.send_ritual_reminders() returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  r record;
  v_now timestamptz := now();
  v_minute int;
  v_day date;
  v_partner_rated boolean;
  v_partner_name text;
  v_id uuid;
  v_count int := 0;
begin
  for r in
    select n.user_id, n.ritual_reminder, cm.couple_id, coalesce(p.timezone, 'UTC') as zone
    from public.notification_prefs n
    join public.couple_members cm on cm.user_id = n.user_id and cm.left_at is null
    left join public.profiles p on p.id = n.user_id
    where n.ritual_reminder is not null
  loop
    v_minute := extract(hour from (v_now at time zone r.zone))::int * 60
              + extract(minute from (v_now at time zone r.zone))::int;
    continue when not (v_minute >= r.ritual_reminder and v_minute < r.ritual_reminder + 15);

    v_day := private.couple_day_at(r.couple_id, v_now);
    continue when exists (
      select 1 from public.day_ratings d
      where d.couple_id = r.couple_id and d.user_id = r.user_id and d.day = v_day
    );

    select exists (
             select 1 from public.day_ratings d
             where d.couple_id = r.couple_id and d.user_id <> r.user_id and d.day = v_day
           ),
           (select pr.display_name from public.couple_members pm join public.profiles pr on pr.id = pm.user_id
            where pm.couple_id = r.couple_id and pm.user_id <> r.user_id and pm.left_at is null limit 1)
      into v_partner_rated, v_partner_name;

    insert into public.notification_outbox (
      user_id, kind, title_key, body_key, body_args, open_link, collapse_key, silent, dedupe_key, status, next_attempt_at
    ) values (
      r.user_id, 'ritual_reminder', 'notif_ritual_reminder_title',
      case when v_partner_rated then 'notif_ritual_reminder_partner_body' else 'notif_ritual_reminder_body' end,
      case when v_partner_rated then jsonb_build_object('name', coalesce(v_partner_name, '')) else '{}'::jsonb end,
      'flove://open/tonight', 'ritual_reminder', private.quiet_now(r.user_id, v_now),
      'ritual_reminder:' || r.user_id::text || ':' || v_day::text, 'pending', v_now
    )
    on conflict (dedupe_key) do nothing
    returning id into v_id;

    if v_id is not null then
      perform private.post_push(v_id);
      v_count := v_count + 1;
    end if;
  end loop;
  return v_count;
end
$$;

revoke execute on function private.send_ritual_reminders() from public, anon, authenticated;
revoke execute on function public.set_mood(text, text), public.rate_day(int, text, text), public.tonight_state(),
  public.send_appreciation(text), public.heart_appreciation(uuid), public.send_nudge() from public, anon;
grant execute on function public.set_mood(text, text), public.rate_day(int, text, text), public.tonight_state(),
  public.send_appreciation(text), public.heart_appreciation(uuid), public.send_nudge() to authenticated;

select cron.schedule('ritual-reminder', '*/15 * * * *', $$select private.send_ritual_reminders()$$);
