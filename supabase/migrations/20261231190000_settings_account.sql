-- M17: couple settings with a day start that changes from the next day, the push after an unpair, the data export and
-- account deletion (docs/design/02-backend.md 4.1 and 4.12, docs/plan/M17-settings-and-account.md).

-- The couple's day can change ----------------------------------------------------------------------------------------
-- A new day start (or time zone) never moves the running day: `pending_day` lasts until `pending_from`, and the new rule
-- counts from there. So a change can't skip a day, repeat one, or hand out a second set of questions (D-254).
alter table public.couples
  add column pending_day_start int check (pending_day_start between 0 and 1439),
  add column pending_timezone text,
  add column pending_from timestamptz,
  add column pending_day date,
  add column day_rule_from timestamptz;

create function private.day_start_at(p_day date, p_day_start int, p_timezone text) returns timestamptz
language sql stable set search_path = ''
as $$ select (p_day::timestamp + make_interval(mins => p_day_start)) at time zone p_timezone $$;

create function private.day_at(p_at timestamptz, p_day_start int, p_timezone text) returns date
language sql stable set search_path = ''
as $$ select ((p_at at time zone p_timezone) - make_interval(mins => p_day_start))::date $$;

create or replace function private.couple_day_at(couple uuid, at_time timestamptz) returns date
language sql stable security definer set search_path = ''
as $$
  select case
    when c.pending_from is null then private.day_at(at_time, c.day_start, c.timezone)
    when at_time >= c.pending_from
      then private.day_at(at_time, coalesce(c.pending_day_start, c.day_start), coalesce(c.pending_timezone, c.timezone))
    else least(private.day_at(at_time, c.day_start, c.timezone), c.pending_day)
  end
  from public.couples c where c.id = couple
$$;

create or replace function private.couple_next_day_start_at(couple uuid, at_time timestamptz) returns timestamptz
language sql stable security definer set search_path = ''
as $$
  select case
    when c.pending_from is null then private.day_start_at(d.day + 1, c.day_start, c.timezone)
    when at_time >= c.pending_from then private.day_start_at(
      d.day + 1, coalesce(c.pending_day_start, c.day_start), coalesce(c.pending_timezone, c.timezone))
    when d.day = c.pending_day then c.pending_from
    else private.day_start_at(d.day + 1, c.day_start, c.timezone)
  end
  from public.couples c, lateral (select private.couple_day_at(c.id, at_time) as day) d
  where c.id = couple
$$;

-- Moves a change whose moment has come into the normal columns. The day functions above don't wait for it.
create function private.settle_day_rules(p_couple uuid default null) returns void
language sql security definer set search_path = ''
as $$
  update public.couples c
  set day_start = coalesce(c.pending_day_start, c.day_start), timezone = coalesce(c.pending_timezone, c.timezone),
      day_rule_from = c.pending_from,
      pending_day_start = null, pending_timezone = null, pending_from = null, pending_day = null
  where c.pending_from <= now() and (p_couple is null or c.id = p_couple)
$$;

-- Plans the day rule of a couple (the row is locked by the caller).
create function private.plan_day_rule(p_couple uuid, p_day_start int, p_timezone text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_row public.couples;
  v_day date;
  v_from timestamptz;
begin
  perform private.settle_day_rules(p_couple);
  select * into v_row from public.couples c where c.id = p_couple;
  v_day := private.couple_day_at(p_couple, now());
  -- the running day ends when the new rule starts the next one, or, if that moment has passed, when it would have ended
  v_from := private.day_start_at(v_day + 1, p_day_start, p_timezone);
  if v_from <= now() or (p_day_start = v_row.day_start and p_timezone = v_row.timezone) then
    v_from := greatest(private.day_start_at(v_day + 1, v_row.day_start, v_row.timezone), now());
  end if;
  update public.couples c
  set pending_day_start = nullif(p_day_start, v_row.day_start), pending_timezone = nullif(p_timezone, v_row.timezone),
      pending_from = v_from, pending_day = v_day
  where c.id = p_couple;
  -- back to what it was, with nothing left to wait for
  update public.couples c
  set pending_from = null, pending_day = null
  where c.id = p_couple and c.pending_day_start is null and c.pending_timezone is null
    and private.day_at(now(), c.day_start, c.timezone) = v_day;
  perform private.settle_day_rules(p_couple);
end
$$;

revoke execute on function private.day_start_at(date, int, text), private.day_at(timestamptz, int, text),
  private.settle_day_rules(uuid), private.plan_day_rule(uuid, int, text) from public, anon, authenticated;

-- The new-day job: as before, but a day that began because the rule changed counts from that moment.
create or replace function private.daily_new_day_tick() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  c record;
  v_day date;
  v_start timestamptz;
  v_set uuid;
begin
  perform private.settle_day_rules();
  for c in select cp.id, cp.timezone, cp.day_start, cp.day_rule_from from public.couples cp where cp.status = 'active' loop
    begin
      v_day := private.couple_day_at(c.id, now());
      v_start := greatest(private.day_start_at(v_day, c.day_start, c.timezone), c.day_rule_from);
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

-- Couple settings ----------------------------------------------------------------------------------------------------

-- Either of us changes what we share; null leaves a value as it is. The partner reads it in the feed (no push).
create function public.update_couple_settings(
  p_day_start int default null, p_together_since date default null, p_timezone text default null
) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.couples;
  v_start int;
  v_zone text;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_day_start is not null and p_day_start not between 0 and 1439 then
    raise exception 'FLOVE:INVALID:day_start';
  end if;
  if p_timezone is not null and not private.valid_timezone(p_timezone) then
    raise exception 'FLOVE:INVALID:timezone';
  end if;
  if p_together_since is not null and (p_together_since > current_date + 1 or p_together_since < date '1900-01-01') then
    raise exception 'FLOVE:INVALID:day';
  end if;
  perform 1 from public.couples c where c.id = v_couple for update;
  perform private.settle_day_rules(v_couple);
  select * into v_row from public.couples c where c.id = v_couple;

  if p_together_since is distinct from v_row.together_since and p_together_since is not null then
    update public.couples set together_since = p_together_since where id = v_couple;
    perform private.emit(v_couple, v_me, 'couple_settings_changed', 'couple', v_couple,
      jsonb_build_object('what', 'together_since', 'day', p_together_since));
  end if;

  v_start := coalesce(v_row.pending_day_start, v_row.day_start);
  v_zone := coalesce(v_row.pending_timezone, v_row.timezone);
  if coalesce(p_day_start, v_start) <> v_start or coalesce(p_timezone, v_zone) <> v_zone then
    perform private.plan_day_rule(v_couple, coalesce(p_day_start, v_start), coalesce(p_timezone, v_zone));
    if coalesce(p_day_start, v_start) <> v_start then
      perform private.emit(v_couple, v_me, 'couple_settings_changed', 'couple', v_couple,
        jsonb_build_object('what', 'day_start', 'minutes', p_day_start));
    end if;
    if coalesce(p_timezone, v_zone) <> v_zone then
      perform private.emit(v_couple, v_me, 'couple_settings_changed', 'couple', v_couple,
        jsonb_build_object('what', 'timezone', 'timezone', p_timezone));
    end if;
  end if;
  return public.get_my_couple();
end
$$;

-- The older single setter follows the same rule now.
create or replace function public.set_couple_timezone(timezone text) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  if timezone is null then
    raise exception 'FLOVE:INVALID:timezone';
  end if;
  perform public.update_couple_settings(p_timezone => timezone);
end
$$;

-- A new name or photo reaches the partner's phone at once: a silent row that only makes it fetch.
create function private.profile_changed() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid;
begin
  select cm.couple_id into v_couple from public.couple_members cm where cm.user_id = new.id and cm.left_at is null;
  if v_couple is not null then
    perform private.emit(v_couple, new.id, 'profile_changed', null, null, '{}'::jsonb, true);
  end if;
  return new;
end
$$;
revoke execute on function private.profile_changed() from public, anon, authenticated;
create trigger profiles_tell_partner after update of display_name, avatar_path on public.profiles
  for each row when (old.display_name is distinct from new.display_name or old.avatar_path is distinct from new.avatar_path)
  execute function private.profile_changed();

-- Hidden automatic events, to bring them back (M13 review L11).
create function public.hidden_events() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
begin
  perform private.require_user();
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  return coalesce((
    select jsonb_agg(jsonb_build_object('id', e.id, 'kind', e.kind, 'title', e.title, 'person_id', e.person_id,
                                        'day', (e.starts_at at time zone c.timezone)::date) order by e.starts_at, e.id)
    from public.events e join public.couples c on c.id = e.couple_id
    where e.couple_id = v_couple and e.auto and e.hidden), '[]'::jsonb);
end
$$;

-- Unpair -------------------------------------------------------------------------------------------------------------

-- As before, and the partner gets a push. It has no feed row: the feed is gone for both of us.
create or replace function public.unpair() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_id uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  perform 1 from public.couples c where c.id = v_couple for update;
  v_partner := private.partner_id(v_couple);
  update public.couple_members set left_at = now() where couple_id = v_couple and left_at is null;
  update public.couples set status = 'ended', ended_at = now() where id = v_couple and status = 'active';
  if not found or v_partner is null then
    return;
  end if;
  insert into public.notification_outbox (
    user_id, kind, title_key, body_key, body_args, open_link, collapse_key, silent, dedupe_key, status, next_attempt_at
  )
  select v_partner, 'unpaired', 'notif_unpaired_title', 'notif_unpaired_body',
         jsonb_build_object('name', p.display_name), 'flove://open/home', 'unpaired',
         private.quiet_now(v_partner, now()), 'unpaired:' || v_couple::text, 'pending', now()
  from public.profiles p where p.id = v_me
  on conflict (dedupe_key) do nothing
  returning id into v_id;
  if v_id is not null then
    perform private.post_push(v_id);
  end if;
end
$$;

-- Export -------------------------------------------------------------------------------------------------------------

-- Exports are private files that only a signed link opens: no policy, so no client can list or read them, the partner
-- included. {user_id}/{timestamp}.json; the nightly job deletes them after 7 days (D-255).
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('exports', 'exports', false, 52428800, array['application/json'])
on conflict (id) do nothing;

-- Everything I may read, as one document. SECURITY INVOKER on purpose: the row policies that guard the app guard the
-- export too, so an answer, a rating or a letter my partner has not shown me cannot be in it. A photo is
-- {"bucket", "path"}; the Edge Function `export-data` turns it into a link.
create function public.export_my_data() returns jsonb
language plpgsql stable security invoker set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
  v_couple uuid := private.my_couple_id();
  v_locale text;
begin
  if v_me is null then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  select p.locale into v_locale from public.profiles p where p.id = v_me;
  return jsonb_build_object(
    'format', 'flove-export', 'version', 1, 'exported_at', now(),
    'profile', (
      select jsonb_build_object('name', p.display_name, 'birthday', p.birthday, 'language', p.locale,
        'timezone', p.timezone, 'love_language', p.love_language, 'relationship_type', p.relationship_type,
        'living_situation', p.living_situation, 'together_since', p.together_since, 'joined_at', p.created_at,
        'photo', case when p.avatar_path is not null then jsonb_build_object('bucket', 'avatars', 'path', p.avatar_path) end)
      from public.profiles p where p.id = v_me),
    'couple', (
      select jsonb_build_object('partner', (select p.display_name from public.profiles p where p.id = private.partner_id(v_couple)),
        'together_since', c.together_since, 'day_start_minutes', c.day_start, 'timezone', c.timezone, 'paired_at', c.created_at,
        'streak', (select jsonb_build_object('current', s.current, 'longest', s.longest) from public.couple_streaks s where s.couple_id = c.id))
      from public.couples c where c.id = v_couple),
    'answers', coalesce((
      select jsonb_agg(private.export_question(a.set_id, a.question_id, a.choice, v_locale) || jsonb_build_object(
          'by', private.export_who(a.user_id), 'answered_at', a.created_at)
          || case when a.text_value is null then '{}'::jsonb else jsonb_build_object('answer', a.text_value) end
        order by a.created_at)
      from public.answers a), '[]'::jsonb),
    'day_ratings', coalesce((
      select jsonb_agg(jsonb_build_object('day', r.day, 'by', private.export_who(r.user_id), 'rating', r.rating, 'mood', r.mood,
        'line', r.line) order by r.day, r.created_at) from public.day_ratings r), '[]'::jsonb),
    'feelings', coalesce((
      select jsonb_agg(jsonb_build_object('at', m.created_at, 'by', private.export_who(m.user_id), 'mood', m.mood, 'note', m.note)
        order by m.created_at) from public.moods m), '[]'::jsonb),
    'appreciations', coalesce((
      select jsonb_agg(jsonb_build_object('at', a.created_at, 'by', private.export_who(a.from_user), 'text', a.body,
        'hearted', a.hearted_at is not null) order by a.created_at) from public.appreciations a), '[]'::jsonb),
    'memories', coalesce((
      select jsonb_agg(jsonb_build_object('title', m.title, 'day', m.happened_on, 'place', m.place_name,
        'by', private.export_who(m.created_by),
        'sides', coalesce((select jsonb_agg(jsonb_build_object('by', private.export_who(d.user_id), 'text', d.body) order by d.created_at)
                           from public.memory_sides d where d.memory_id = m.id), '[]'::jsonb),
        'photos', coalesce((select jsonb_agg(jsonb_build_object('bucket', 'couple-media', 'path', f.path) order by f.position, f.created_at)
                            from public.memory_photos f where f.memory_id = m.id), '[]'::jsonb))
        order by m.happened_on, m.created_at) from public.memories m), '[]'::jsonb),
    -- what I wrote, and of my partner's letters the ones I opened
    'letters', coalesce((
      select jsonb_agg(jsonb_build_object('title', l.title, 'by', private.export_who(l.from_user), 'occasion', l.occasion,
        'status', l.status, 'text', b.body, 'sealed_at', l.sealed_at, 'opened_at', l.opened_at,
        'photo', case when b.photo_path is not null then jsonb_build_object('bucket', 'couple-media', 'path', b.photo_path) end)
        order by l.created_at)
      from public.letters l join public.letter_bodies b on b.letter_id = l.id
      where l.from_user = v_me or l.status = 'opened'), '[]'::jsonb),
    'messages', coalesce((
      select jsonb_agg(jsonb_build_object('at', t.created_at, 'by', private.export_who(t.author_id), 'about', t.subject_type, 'text', t.body)
        order by t.created_at) from public.thread_messages t), '[]'::jsonb),
    'events', coalesce((
      select jsonb_agg(jsonb_build_object('title', e.title, 'kind', e.kind, 'starts_at', e.starts_at, 'ends_at', e.ends_at,
        'all_day', e.all_day, 'repeats', e.recurrence, 'notes', e.notes) order by e.starts_at)
      from public.events e where not e.hidden), '[]'::jsonb),
    -- my own game answers with the words that were on the card, and the results we both saw; never my partner's answers
    'games', coalesce((
      select jsonb_agg(jsonb_build_object('deck', d.title, 'type', r.type_key, 'status', r.status, 'played_at', r.created_at,
        'my_answers', coalesce((
          select jsonb_agg(jsonb_build_object('card', v.body, 'role', a.role, 'answer', a.value, 'passed', a.passed) order by rp.position, a.role)
          from public.game_round_prompts rp
          join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
          join public.game_answers a on a.round_prompt_id = rp.id and a.user_id = v_me and a.deleted_at is null
          where rp.round_id = r.id), '[]'::jsonb),
        'result', (select g.summary from public.game_results g where g.round_id = r.id and r.status = 'complete'))
        order by r.created_at)
      from public.game_rounds r join public.game_decks d on d.id = r.deck_id), '[]'::jsonb),
    'experiments', coalesce((
      select jsonb_agg(jsonb_build_object('title', x.title, 'from', x.starts_on, 'until', x.ends_on, 'status', x.status)
        order by x.starts_on) from public.game_experiments x), '[]'::jsonb),
    'checkins', coalesce((
      select jsonb_agg(jsonb_build_object('week', c.week, 'answers', coalesce((
          select jsonb_agg(jsonb_build_object('question', k.question, 'by', private.export_who(a.user_id), 'answer', a.value) order by k.position, a.updated_at)
          from public.checkin_answers a join public.checkin_cards k on k.checkin_id = a.checkin_id and k.question_key = a.question_key
          where a.checkin_id = c.id), '[]'::jsonb)) order by c.week)
      from public.checkins c), '[]'::jsonb),
    'my_cup', (select x.scores from public.cup_results x where x.couple_id = v_couple order by x.created_at desc limit 1),
    'my_date_ideas', coalesce((
      select jsonb_agg(jsonb_build_object('idea', i.title, 'vote', v.vote) order by v.voted_at)
      from public.date_idea_votes v join public.date_ideas i on i.id = v.idea_id where v.user_id = v_me), '[]'::jsonb),
    'bucket_list', coalesce((
      select jsonb_agg(jsonb_build_object('title', b.title, 'done_at', b.done_at) order by b.created_at)
      from public.bucket_items b), '[]'::jsonb),
    'notifications', (select to_jsonb(n) - 'user_id' from public.notification_prefs n where n.user_id = v_me)
  );
end
$$;

-- "me" or "partner", so the file holds no ids.
create function private.export_who(p_user uuid) returns text
language sql stable set search_path = ''
as $$ select case when p_user = auth.uid() then 'me' else 'partner' end $$;

-- The words of a question and of the chosen option: clients can't read those tables, so this one looks them up.
create function private.export_question(p_set uuid, p_question uuid, p_choice int, p_locale text) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('day', s.day, 'question', coalesce(t.prompt, en.prompt),
    'answer', coalesce((coalesce(t.options, en.options))[p_choice + 1],
                       case when q.kind = 'yes_no' then (array['yes', 'no'])[p_choice + 1] end))
  from public.questions q
  join public.daily_sets s on s.id = p_set
  left join public.question_texts en on en.question_id = q.id and en.locale = 'en'
  left join public.question_texts t on t.question_id = q.id and t.locale = p_locale
  where q.id = p_question
$$;
revoke execute on function private.export_who(uuid), private.export_question(uuid, uuid, int, text) from public, anon;
grant execute on function private.export_who(uuid), private.export_question(uuid, uuid, int, text) to authenticated;

-- Deletion (service role only: the Edge Functions `delete-account` and `purge-files`) ---------------------------------

-- Every file that belongs to one account: photo, exports, and what they uploaded for a couple.
create function public.account_files(p_user uuid) returns table (bucket text, path text)
language sql stable security definer set search_path = ''
as $$
  select o.bucket_id, o.name
  from storage.objects o
  where (o.bucket_id in ('avatars', 'exports') and (storage.foldername(o.name))[1] = p_user::text)
     or (o.bucket_id = 'couple-media' and coalesce(o.owner_id, o.owner::text) = p_user::text)
  order by 1, 2
$$;

-- Deletes ended couples nobody belongs to any more, then lists files without an owner: folders of couples and accounts
-- that are gone, and exports older than 7 days. The caller deletes them through the storage API. Safe to repeat.
create function public.purge_orphans(p_limit int default 1000) returns table (bucket text, path text)
language plpgsql security definer set search_path = ''
as $$
#variable_conflict use_column
begin
  delete from public.couples c
  where c.status = 'ended' and not exists (select 1 from public.couple_members m where m.couple_id = c.id);
  return query
    select o.bucket_id, o.name
    from storage.objects o
    where (o.bucket_id = 'couple-media' and not exists (
             select 1 from public.couples c where c.id::text = (storage.foldername(o.name))[1]))
       or (o.bucket_id in ('avatars', 'exports') and not exists (
             select 1 from public.profiles p where p.id::text = (storage.foldername(o.name))[1]))
       or (o.bucket_id = 'exports' and o.created_at < now() - interval '7 days')
    order by o.created_at
    limit p_limit;
end
$$;

-- Every night: `purge-files` (the same call and secret as send-push; nothing happens until Vault holds both).
create function private.post_purge() returns void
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
    url := v_url || '/functions/v1/purge-files',
    body := '{}'::jsonb,
    headers := jsonb_build_object('Content-Type', 'application/json', 'x-flove-hook', v_secret),
    timeout_milliseconds := 60000
  );
end
$$;
select cron.schedule('purge-files', '30 3 * * *', $$select private.post_purge()$$);

-- Grants -------------------------------------------------------------------------------------------------------------
revoke execute on function public.update_couple_settings(int, date, text), public.hidden_events(), public.export_my_data()
  from public, anon;
grant execute on function public.update_couple_settings(int, date, text), public.hidden_events(), public.export_my_data()
  to authenticated;
revoke execute on function public.account_files(uuid), public.purge_orphans(int) from public, anon, authenticated;
grant execute on function public.account_files(uuid), public.purge_orphans(int) to service_role;
revoke execute on function private.post_purge() from public, anon, authenticated;
