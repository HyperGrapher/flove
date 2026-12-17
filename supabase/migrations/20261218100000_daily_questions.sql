-- M05: daily questions, reveal rule, threads and reads (docs/design/02-backend.md 4.2 and 4.3).

-- Catalog (content, written by migrations only; the app reads it through get_today_set) ----------------------
create table public.question_categories (
  slug text primary key,
  sort int not null default 0
);

create table public.questions (
  id uuid primary key default gen_random_uuid(),
  key text not null unique check (key ~ '^[a-z0-9_]{1,60}$'),
  category text not null references public.question_categories (slug),
  depth int not null check (depth between 1 and 3),
  kind text not null check (kind in ('guess', 'pick_one', 'yes_no', 'write')),
  premium boolean not null default false,
  active boolean not null default true,
  tags text[] not null default '{}',
  created_at timestamptz not null default now()
);

create table public.question_texts (
  question_id uuid not null references public.questions (id) on delete cascade,
  locale text not null check (locale in ('en', 'de')),
  prompt text not null check (char_length(prompt) between 1 and 200),
  options text[],
  primary key (question_id, locale)
);

-- A couple's four questions per couple day ---------------------------------------------------------------------
create table public.daily_sets (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  day date not null,
  created_at timestamptz not null default now(),
  unique (couple_id, day)
);

-- `id` is the subject of the question's thread: the same question can come back after the catalog restarts.
create table public.daily_set_items (
  id uuid not null unique default gen_random_uuid(),
  set_id uuid not null references public.daily_sets (id) on delete cascade,
  position int not null check (position between 1 and 4),
  question_id uuid not null references public.questions (id),
  primary key (set_id, position),
  unique (set_id, question_id)
);

create table public.answers (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  set_id uuid not null references public.daily_sets (id) on delete cascade,
  question_id uuid not null references public.questions (id),
  user_id uuid not null references public.profiles (id) on delete cascade,
  choice int check (choice between 0 and 9),
  text_value text check (char_length(text_value) between 1 and 1000),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (set_id, question_id, user_id),
  check ((choice is null) <> (text_value is null))
);
create index answers_set_question_idx on public.answers (set_id, question_id);

create table public.thread_messages (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  subject_type text not null check (subject_type in ('question', 'ritual', 'game', 'letter', 'memory')),
  subject_id uuid not null,
  author_id uuid not null references public.profiles (id) on delete cascade,
  body text not null check (char_length(body) between 1 and 1000),
  created_at timestamptz not null default now()
);
create index thread_messages_subject_idx on public.thread_messages (couple_id, subject_type, subject_id, created_at);

create table public.reads (
  user_id uuid not null references public.profiles (id) on delete cascade,
  subject_type text not null,
  subject_id uuid not null,
  last_read_at timestamptz not null default now(),
  primary key (user_id, subject_type, subject_id)
);

alter table public.question_categories enable row level security;
alter table public.questions enable row level security;
alter table public.question_texts enable row level security;
alter table public.daily_sets enable row level security;
alter table public.daily_set_items enable row level security;
alter table public.answers enable row level security;
alter table public.thread_messages enable row level security;
alter table public.reads enable row level security;

revoke all on public.question_categories, public.questions, public.question_texts, public.daily_sets,
  public.daily_set_items, public.answers, public.thread_messages, public.reads from anon, authenticated;
-- The catalog and the sets are only reachable through the functions below. Answers, thread messages and my reads can be
-- selected; every write goes through a function.
grant select on public.answers, public.thread_messages, public.reads to authenticated;

-- Reveal rule -------------------------------------------------------------------------------------------------------
create function private.has_answered(p_set uuid, p_question uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.answers a
    where a.set_id = p_set and a.question_id = p_question and a.user_id = auth.uid()
  )
$$;

-- Who may read the messages of a subject. Questions: only after answering that question. Other subject types are
-- opened by the milestone that introduces them (create or replace this function there).
create function private.can_read_thread(p_type text, p_subject uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select case p_type
    when 'question' then exists (
      select 1
      from public.daily_set_items i
      join public.daily_sets s on s.id = i.set_id
      where i.id = p_subject
        and s.couple_id = private.my_couple_id()
        and private.has_answered(i.set_id, i.question_id)
    )
    else false
  end
$$;

revoke execute on function private.has_answered(uuid, uuid), private.can_read_thread(text, uuid) from public, anon;
grant execute on function private.has_answered(uuid, uuid), private.can_read_thread(text, uuid) to authenticated;

create policy answers_select_reveal on public.answers for select to authenticated
  using (
    couple_id = (select private.my_couple_id())
    and (user_id = (select auth.uid()) or private.has_answered(set_id, question_id))
  );

create policy thread_messages_select on public.thread_messages for select to authenticated
  using (couple_id = (select private.my_couple_id()) and private.can_read_thread(subject_type, subject_id));

create policy reads_select_own on public.reads for select to authenticated
  using (user_id = (select auth.uid()));

-- Today's set -------------------------------------------------------------------------------------------------------
-- Picks the questions of a new set: one per kind when possible (guess, pick one, yes/no, write) with a depth mix of
-- 2 light, 1 medium, 1 deep. A question the couple has not seen always wins over one they have; when everything has
-- been seen, the least recently used comes first. Premium questions only for premium couples.
create function private.fill_daily_set(p_couple uuid, p_set uuid, p_premium boolean) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_kinds text[] := array['guess', 'pick_one', 'yes_no', 'write'];
  v_depths int[] := array[1, 1, 2, 3];
  v_chosen uuid[] := '{}';
  v_q uuid;
  v_i int;
begin
  for v_i in 1..4 loop
    select q.id into v_q
    from public.questions q
    left join lateral (
      select max(s.day) as last_day
      from public.daily_set_items i
      join public.daily_sets s on s.id = i.set_id
      where s.couple_id = p_couple and i.question_id = q.id and s.id <> p_set
    ) seen on true
    where q.active and (not q.premium or p_premium) and q.id <> all (v_chosen)
    order by (seen.last_day is not null), (q.kind <> v_kinds[v_i]), (q.depth <> v_depths[v_i]), seen.last_day, random()
    limit 1;
    exit when v_q is null;
    insert into public.daily_set_items (set_id, position, question_id) values (p_set, v_i, v_q);
    v_chosen := v_chosen || v_q;
  end loop;
end
$$;
revoke execute on function private.fill_daily_set(uuid, uuid, boolean) from public, anon, authenticated;

create function private.daily_set_json(p_set uuid, p_me uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object(
    'set_id', s.id,
    'day', s.day,
    'next_day_start', private.couple_next_day_start_at(s.couple_id, now()),
    'items', coalesce((
      select jsonb_agg(jsonb_build_object(
        'item_id', i.id,
        'position', i.position,
        'question_id', q.id,
        'key', q.key,
        'kind', q.kind,
        'depth', q.depth,
        'prompt', coalesce(tl.prompt, te.prompt),
        'options', case when tl.prompt is not null then to_jsonb(tl.options) else to_jsonb(te.options) end,
        'mine', exists (select 1 from public.answers a where a.set_id = s.id and a.question_id = q.id and a.user_id = p_me),
        'theirs', exists (select 1 from public.answers a where a.set_id = s.id and a.question_id = q.id and a.user_id <> p_me)
      ) order by i.position)
      from public.daily_set_items i
      join public.questions q on q.id = i.question_id
      left join public.question_texts tl on tl.question_id = q.id
        and tl.locale = (select p.locale from public.profiles p where p.id = p_me)
      left join public.question_texts te on te.question_id = q.id and te.locale = 'en'
      where i.set_id = s.id
    ), '[]'::jsonb)
  )
  from public.daily_sets s where s.id = p_set
$$;
revoke execute on function private.daily_set_json(uuid, uuid) from public, anon, authenticated;

-- Creation is race-safe: the second partner's insert waits for the first one's transaction (items included) and then
-- reads the same set.
create function public.get_today_set() returns jsonb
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
  insert into public.daily_sets (couple_id, day) values (v_couple, private.couple_day_at(v_couple, now()))
  on conflict (couple_id, day) do nothing
  returning id into v_set;
  if v_set is not null then
    perform private.fill_daily_set(v_couple, v_set, public.is_premium(v_couple));
  else
    select s.id into v_set from public.daily_sets s
    where s.couple_id = v_couple and s.day = private.couple_day_at(v_couple, now());
  end if;
  return private.daily_set_json(v_set, v_me);
end
$$;

-- Answers -----------------------------------------------------------------------------------------------------------
-- An answer can be changed until the partner has answered the same question; after that it is locked.
create function public.submit_answer(set_id uuid, question_id uuid, choice int, text_value text) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_day date;
  v_item uuid;
  v_kind text;
  v_options int;
  v_text text := nullif(btrim(text_value), '');
  v_mine int;
  v_total int;
  v_partner int;
  v_key text;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select s.day into v_day from public.daily_sets s where s.id = submit_answer.set_id and s.couple_id = v_couple;
  if v_day is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_day < private.couple_day_at(v_couple, now()) - 1 then
    raise exception 'FLOVE:EXPIRED';
  end if;
  select i.id, q.kind, q.key, coalesce(array_length(te.options, 1), 0)
    into v_item, v_kind, v_key, v_options
  from public.daily_set_items i
  join public.questions q on q.id = i.question_id
  left join public.question_texts te on te.question_id = q.id and te.locale = 'en'
  where i.set_id = submit_answer.set_id and i.question_id = submit_answer.question_id;
  if v_item is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;

  if v_kind = 'write' then
    if choice is not null or v_text is null or char_length(v_text) > 1000 then
      raise exception 'FLOVE:INVALID:text';
    end if;
  elsif choice is null or text_value is not null
        or choice < 0 or choice >= (case when v_kind = 'yes_no' then 2 else v_options end) then
    raise exception 'FLOVE:INVALID:choice';
  end if;

  if exists (select 1 from public.answers a
             where a.set_id = submit_answer.set_id and a.question_id = submit_answer.question_id and a.user_id <> v_me) then
    if exists (select 1 from public.answers a
               where a.set_id = submit_answer.set_id and a.question_id = submit_answer.question_id and a.user_id = v_me) then
      raise exception 'FLOVE:ALREADY_ANSWERED';
    end if;
  end if;

  if exists (select 1 from public.answers a
             where a.set_id = submit_answer.set_id and a.question_id = submit_answer.question_id and a.user_id = v_me) then
    update public.answers a set choice = submit_answer.choice, text_value = v_text, updated_at = now()
    where a.set_id = submit_answer.set_id and a.question_id = submit_answer.question_id and a.user_id = v_me;
    return jsonb_build_object('changed', true);
  end if;

  insert into public.answers (couple_id, set_id, question_id, user_id, choice, text_value)
  values (v_couple, submit_answer.set_id, submit_answer.question_id, v_me, submit_answer.choice, v_text);

  select count(*) filter (where a.user_id = v_me), count(*) filter (where a.user_id <> v_me)
    into v_mine, v_partner
  from public.answers a where a.set_id = submit_answer.set_id;
  select count(*) into v_total from public.daily_set_items i where i.set_id = submit_answer.set_id;

  -- the payload never carries an answer value
  perform private.emit(v_couple, v_me, 'question_answered', 'question', v_item,
    jsonb_build_object('question_key', v_key, 'kind', v_kind, 'set_id', submit_answer.set_id, 'count', v_mine));
  if v_mine = v_total and v_partner = v_total then
    perform private.emit(v_couple, v_me, 'questions_completed', 'question', null,
      jsonb_build_object('set_id', submit_answer.set_id));
  end if;
  return jsonb_build_object('changed', false, 'count', v_mine);
end
$$;

-- Threads and reads -------------------------------------------------------------------------------------------------
create function public.post_thread_message(subject_type text, subject_id uuid, body text) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_body text := btrim(body);
  v_row public.thread_messages;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if not private.can_read_thread(subject_type, subject_id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_body is null or char_length(v_body) not between 1 and 1000 then
    raise exception 'FLOVE:INVALID:body';
  end if;
  insert into public.thread_messages (couple_id, subject_type, subject_id, author_id, body)
  values (v_couple, post_thread_message.subject_type, post_thread_message.subject_id, v_me, v_body)
  returning * into v_row;
  perform private.emit(v_couple, v_me, 'thread_message', post_thread_message.subject_type, post_thread_message.subject_id,
    jsonb_build_object('subject_type', post_thread_message.subject_type, 'subject_id', post_thread_message.subject_id));
  return jsonb_build_object('id', v_row.id, 'created_at', v_row.created_at);
end
$$;

create function public.mark_read(subject_type text, subject_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  if not private.can_read_thread(subject_type, subject_id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  insert into public.reads (user_id, subject_type, subject_id, last_read_at)
  values (v_me, mark_read.subject_type, mark_read.subject_id, now())
  on conflict on constraint reads_pkey do update set last_read_at = now();
end
$$;

revoke execute on function public.get_today_set(), public.submit_answer(uuid, uuid, int, text),
  public.post_thread_message(text, uuid, text), public.mark_read(text, uuid) from public, anon;
grant execute on function public.get_today_set(), public.submit_answer(uuid, uuid, int, text),
  public.post_thread_message(text, uuid, text), public.mark_read(text, uuid) to authenticated;

alter publication supabase_realtime add table public.thread_messages;
