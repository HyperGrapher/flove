-- Review M17 2026-12-23: the day starts before noon (H1), the export holds what I wrote in earlier couples (M1) and the
-- rest of my own data (M3), and the unpair push is quiet, not silent, in quiet hours (M2).

-- H1: a day start from noon on would date most of the day with yesterday (D-285) ---------------------------------------

create or replace function public.update_couple_settings(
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
  -- from midnight to 11:59
  if p_day_start is not null and p_day_start not between 0 and 719 then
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

-- Couples that already chose a later start go to 04:00. It waits for the next day like any change, with no feed row.
create function private.reset_late_day_starts() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  c record;
begin
  for c in
    select cp.id, coalesce(cp.pending_timezone, cp.timezone) as zone from public.couples cp
    where coalesce(cp.pending_day_start, cp.day_start) >= 720
    for update
  loop
    perform private.plan_day_rule(c.id, 240, c.zone);
  end loop;
end
$$;
revoke execute on function private.reset_late_day_starts() from public, anon, authenticated;
select private.reset_late_day_starts();

-- M2: quiet hours quiet the unpair push, they don't swallow it: it has no feed row to fall back on --------------------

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
    user_id, kind, title_key, body_key, body_args, open_link, collapse_key, silent, quiet, dedupe_key, status,
    next_attempt_at
  )
  select v_partner, 'unpaired', 'notif_unpaired_title', 'notif_unpaired_body',
         jsonb_build_object('name', p.display_name), 'flove://open/home', 'unpaired',
         false, private.quiet_now(v_partner, now()), 'unpaired:' || v_couple::text, 'pending', now()
  from public.profiles p where p.id = v_me
  on conflict (dedupe_key) do nothing
  returning id into v_id;
  if v_id is not null then
    perform private.post_push(v_id);
  end if;
end
$$;

-- M1 and M3: the export ----------------------------------------------------------------------------------------------
-- The row policies only know the current couple, so these two read as their owner. Every query is filtered to the
-- caller's own rows (auth.uid()).

-- What is mine in one couple beyond what the app shows in lists (M3).
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object(
    'my_wishes', coalesce((
      select jsonb_agg(jsonb_build_object('at', g.created_at, 'deck', d.title, 'area', g.focus_area, 'wish', g.wish)
        order by g.created_at)
      from public.game_growth g
      join public.game_rounds r on r.id = g.round_id
      join public.game_decks d on d.id = r.deck_id
      where g.user_id = auth.uid() and r.couple_id = p_couple), '[]'::jsonb),
    -- the event's title only when I wrote it, or while the calendar is still mine to read
    'my_event_answers', coalesce((
      select jsonb_agg(jsonb_build_object('starts_at', e.starts_at, 'answer', x.status, 'answered_at', x.updated_at)
        || case when e.created_by = auth.uid() or p_couple = private.my_couple_id()
                then jsonb_build_object('title', e.title) else '{}'::jsonb end
        order by x.updated_at)
      from public.event_responses x join public.events e on e.id = x.event_id
      where x.user_id = auth.uid() and x.couple_id = p_couple), '[]'::jsonb),
    'my_reactions', coalesce((
      select jsonb_agg(jsonb_build_object('at', y.at, 'on', y.what, 'card', y.card, 'reaction', y.reaction) order by y.at)
      from (
        select x.created_at as at, 'game' as what, v.body as card, x.reaction
        from public.game_reactions x
        join public.game_round_prompts rp on rp.id = x.round_prompt_id
        join public.game_rounds r on r.id = rp.round_id
        join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
        where x.user_id = auth.uid() and r.couple_id = p_couple
        union all
        select x.created_at, 'checkin', k.question, x.reaction
        from public.checkin_reactions x
        join public.checkin_cards k on k.id = x.card_id
        join public.checkins c on c.id = k.checkin_id
        where x.user_id = auth.uid() and c.couple_id = p_couple
      ) y), '[]'::jsonb),
    'my_nudges', coalesce((
      select jsonb_agg(jsonb_build_object('day', n.day, 'at', n.created_at) order by n.created_at)
      from public.nudges n where n.from_user = auth.uid() and n.couple_id = p_couple), '[]'::jsonb)
  )
$$;

-- What I wrote in the couples I have left (M1). Nothing the former partner wrote, except a memory's title next to my
-- own side of it.
create function private.export_earlier(p_locale text) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select coalesce(jsonb_agg(jsonb_build_object(
    'paired_at', cp.created_at, 'ended_at', cp.ended_at,
    'answers', coalesce((
      select jsonb_agg(private.export_question(a.set_id, a.question_id, a.choice, p_locale)
        || jsonb_build_object('answered_at', a.created_at)
        || case when a.text_value is null then '{}'::jsonb else jsonb_build_object('answer', a.text_value) end
        order by a.created_at)
      from public.answers a where a.couple_id = cp.id and a.user_id = auth.uid()), '[]'::jsonb),
    'day_ratings', coalesce((
      select jsonb_agg(jsonb_build_object('day', r.day, 'rating', r.rating, 'mood', r.mood, 'line', r.line) order by r.day)
      from public.day_ratings r where r.couple_id = cp.id and r.user_id = auth.uid()), '[]'::jsonb),
    'feelings', coalesce((
      select jsonb_agg(jsonb_build_object('at', m.created_at, 'mood', m.mood, 'note', m.note) order by m.created_at)
      from public.moods m where m.couple_id = cp.id and m.user_id = auth.uid()), '[]'::jsonb),
    'appreciations', coalesce((
      select jsonb_agg(jsonb_build_object('at', a.created_at, 'text', a.body) order by a.created_at)
      from public.appreciations a where a.couple_id = cp.id and a.from_user = auth.uid()), '[]'::jsonb),
    'memories', coalesce((
      select jsonb_agg(jsonb_build_object('title', m.title, 'day', m.happened_on, 'place', m.place_name,
        'my_side', (select d.body from public.memory_sides d where d.memory_id = m.id and d.user_id = auth.uid()),
        'photos', coalesce((
          select jsonb_agg(jsonb_build_object('bucket', 'couple-media', 'path', f.path) order by f.position, f.created_at)
          from public.memory_photos f
          join storage.objects o on o.bucket_id = 'couple-media' and o.name = f.path
          where f.memory_id = m.id and coalesce(o.owner_id, o.owner::text) = auth.uid()::text), '[]'::jsonb))
        order by m.happened_on, m.created_at)
      from public.memories m where m.couple_id = cp.id and m.created_by = auth.uid()), '[]'::jsonb),
    'my_sides_on_partner_memories', coalesce((
      select jsonb_agg(jsonb_build_object('memory', m.title,
        'text', (select d.body from public.memory_sides d where d.memory_id = m.id and d.user_id = auth.uid()),
        'photos', coalesce(p.photos, '[]'::jsonb)) order by m.happened_on, m.created_at)
      from public.memories m
      left join lateral (
        select jsonb_agg(jsonb_build_object('bucket', 'couple-media', 'path', f.path) order by f.position, f.created_at)
          as photos
        from public.memory_photos f
        join storage.objects o on o.bucket_id = 'couple-media' and o.name = f.path
        where f.memory_id = m.id and coalesce(o.owner_id, o.owner::text) = auth.uid()::text
      ) p on true
      where m.couple_id = cp.id and m.created_by <> auth.uid() and (p.photos is not null or exists (
        select 1 from public.memory_sides d where d.memory_id = m.id and d.user_id = auth.uid()))), '[]'::jsonb),
    'letters', coalesce((
      select jsonb_agg(jsonb_build_object('title', l.title, 'occasion', l.occasion, 'status', l.status, 'text', b.body,
        'sealed_at', l.sealed_at,
        'photo', case when b.photo_path is not null then jsonb_build_object('bucket', 'couple-media', 'path', b.photo_path) end)
        order by l.created_at)
      from public.letters l join public.letter_bodies b on b.letter_id = l.id
      where l.couple_id = cp.id and l.from_user = auth.uid()), '[]'::jsonb),
    'messages', coalesce((
      select jsonb_agg(jsonb_build_object('at', t.created_at, 'about', t.subject_type, 'text', t.body) order by t.created_at)
      from public.thread_messages t where t.couple_id = cp.id and t.author_id = auth.uid()), '[]'::jsonb),
    'games', coalesce((
      select jsonb_agg(jsonb_build_object('deck', d.title, 'type', r.type_key, 'played_at', r.created_at,
        'my_answers', mine.answers) order by r.created_at)
      from public.game_rounds r
      join public.game_decks d on d.id = r.deck_id
      join lateral (
        select jsonb_agg(jsonb_build_object('card', v.body, 'role', a.role, 'answer', a.value, 'passed', a.passed)
          order by rp.position, a.role) as answers
        from public.game_round_prompts rp
        join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
        join public.game_answers a on a.round_prompt_id = rp.id and a.user_id = auth.uid() and a.deleted_at is null
        where rp.round_id = r.id
      ) mine on mine.answers is not null
      where r.couple_id = cp.id), '[]'::jsonb),
    'checkins', coalesce((
      select jsonb_agg(jsonb_build_object('week', c.week, 'answers', mine.answers) order by c.week)
      from public.checkins c
      join lateral (
        select jsonb_agg(jsonb_build_object('question', k.question, 'answer', a.value) order by k.position) as answers
        from public.checkin_answers a
        join public.checkin_cards k on k.checkin_id = a.checkin_id and k.question_key = a.question_key
        where a.checkin_id = c.id and a.user_id = auth.uid()
      ) mine on mine.answers is not null
      where c.couple_id = cp.id), '[]'::jsonb)
  ) || private.export_own_extras(cp.id) order by cp.created_at), '[]'::jsonb)
  from public.couple_members me
  join public.couples cp on cp.id = me.couple_id
  where me.user_id = auth.uid() and me.left_at is not null
$$;
revoke execute on function private.export_own_extras(uuid), private.export_earlier(text) from public, anon;
grant execute on function private.export_own_extras(uuid), private.export_earlier(text) to authenticated;

-- As in M17, with my own extras and the earlier couples added at the end.
create or replace function public.export_my_data() returns jsonb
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
    'notifications', (select to_jsonb(n) - 'user_id' from public.notification_prefs n where n.user_id = v_me),
    'my_game_settings', (
      select jsonb_build_object('comfort_level', g.comfort, 'insights_consent_at', g.insights_consent_at)
      from public.game_prefs g where g.user_id = v_me),
    'earlier_couples', private.export_earlier(v_locale)
  ) || private.export_own_extras(v_couple);
end
$$;
