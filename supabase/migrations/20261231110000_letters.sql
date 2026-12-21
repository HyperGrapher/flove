-- M12: Open When letters (docs/plan/M12-letters.md, docs/design/02-backend.md section 4.8).
-- The sender writes a letter for the partner. The text (and photo) live in `letter_bodies`, which the receiver can
-- read only once the letter is delivered or opened. Drafts are the sender's alone. Writes go through functions
-- (limits, states, feed events), so the tables are select-only for clients.
-- Delivery: `date` letters by the `deliver-letters` job (and when the receiver opens one that is already due),
-- `mood` letters when the receiver shares a matching feeling (trigger on `moods`), `anytime` letters at sealing.

create table public.letters (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  from_user uuid not null references public.profiles (id) on delete cascade,
  to_user uuid not null references public.profiles (id) on delete cascade,
  title text not null check (char_length(title) between 1 and 80),
  occasion text not null check (occasion in ('date', 'feel_sad', 'miss_me', 'cant_sleep', 'anniversary', 'anytime')),
  -- named trigger_kind (not trigger): the design's `trigger` column, renamed to avoid the keyword (D-154)
  trigger_kind text not null check (trigger_kind in ('date', 'mood', 'anytime')),
  open_at timestamptz,
  trigger_moods text[] not null default '{}',
  status text not null default 'draft' check (status in ('draft', 'sealed', 'delivered', 'opened')),
  sealed_at timestamptz,
  delivered_at timestamptz,
  opened_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint letters_not_to_self check (from_user <> to_user),
  constraint letters_date_has_time check (trigger_kind <> 'date' or open_at is not null),
  constraint letters_mood_has_moods check (trigger_kind <> 'mood' or cardinality(trigger_moods) > 0)
);
create index letters_couple_created_idx on public.letters (couple_id, created_at desc);
create index letters_due_idx on public.letters (trigger_kind, status, open_at);

create table public.letter_bodies (
  letter_id uuid primary key references public.letters (id) on delete cascade,
  body text not null check (char_length(body) between 1 and 5000),
  -- the photo's object path (`{couple}/letters/{uuid}.webp`); here, not on `letters`, so a receiver cannot learn
  -- that a sealed letter has a photo (D-155)
  photo_path text check (photo_path is null or char_length(photo_path) between 1 and 300)
);

alter table public.letters enable row level security;
alter table public.letter_bodies enable row level security;

revoke all on public.letters, public.letter_bodies from anon, authenticated;
grant select on public.letters, public.letter_bodies to authenticated;

-- Drafts are visible to the sender only; the receiver sees a letter from its sealing (title, occasion, countdown).
create policy letters_select on public.letters for select to authenticated
  using (
    couple_id = (select private.my_couple_id())
    and (from_user = (select auth.uid()) or status <> 'draft')
  );

-- The body and photo: the sender always, the receiver only once the letter is delivered or opened.
create policy letter_bodies_select on public.letter_bodies for select to authenticated
  using (
    exists (
      select 1 from public.letters l
      where l.id = letter_bodies.letter_id
        and l.couple_id = (select private.my_couple_id())
        and (l.from_user = (select auth.uid()) or l.status in ('delivered', 'opened'))
    )
  );

-- Storage: the photo object of a letter is readable by its sender, and by its receiver once delivered. Other objects
-- of the couple keep the old rule. Without this a partner could list `{couple}/letters/` and see a photo early.
create function private.can_read_letter_object(p_name text) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1
    from public.letter_bodies b
    join public.letters l on l.id = b.letter_id
    where b.photo_path = p_name
      and (l.from_user = auth.uid() or (l.to_user = auth.uid() and l.status in ('delivered', 'opened')))
  )
$$;
revoke execute on function private.can_read_letter_object(text) from public, anon;
grant execute on function private.can_read_letter_object(text) to authenticated;

drop policy if exists couple_media_select_member on storage.objects;
create policy couple_media_select_member on storage.objects for select to authenticated
  using (
    bucket_id = 'couple-media'
    and (storage.foldername(name))[1] = (select private.my_couple_id())::text
    and (
      (storage.foldername(name))[2] is distinct from 'letters'
      or (select private.can_read_letter_object(name))
    )
  );

-- Feed and push -----------------------------------------------------------------------------------------------------
-- `letter_sealed` (the receiver sees a sealed letter is waiting) pushes and opens the Letters list; `letter_delivered`
-- (it is ready to open) pushes and opens the letter. `letter_opened` is in the feed only. The event's actor is the
-- sender, so the receiver is the only one pushed. Feed types: docs/design/05-feed.md.
alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('letter_sealed', 'notif_letter_sealed_title', 'notif_letter_sealed_body', 'letters', false),
  ('letter_delivered', 'notif_letter_delivered_title', 'notif_letter_delivered_body', 'letter', true);

-- Letter threads: a letter's thread opens the letter (the push of a thread message on a letter, see below).
-- Replaces the outbox trigger of 20261231100200_memories_review_fixes.sql; only the link of a letter thread is new.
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

-- Threads: a letter's thread is readable (and writable) by both partners once the letter is delivered or opened.
-- Replaces 20261218100000_daily_questions.sql's can_read_thread; the question branch is unchanged.
create or replace function private.can_read_thread(p_type text, p_subject uuid) returns boolean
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
    when 'letter' then exists (
      select 1
      from public.letters l
      where l.id = p_subject
        and l.couple_id = private.my_couple_id()
        and l.status in ('delivered', 'opened')
    )
    else false
  end
$$;

-- Helpers -----------------------------------------------------------------------------------------------------------

-- Letters I may open now: a delivered one, or a date letter whose time has come (the job may not have run yet).
-- Sealed-undelivered letters are not visible here (the job or the receiver's action delivers them).
create function private.deliver_letter(p_letter public.letters, p_silent boolean) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  update public.letters
  set status = 'delivered', delivered_at = now(), updated_at = now()
  where id = p_letter.id;
  perform private.emit(p_letter.couple_id, p_letter.from_user, 'letter_delivered', 'letter', p_letter.id,
    '{}'::jsonb, p_silent);
end
$$;
revoke execute on function private.deliver_letter(public.letters, boolean) from public, anon, authenticated;

-- The `deliver-letters` job: date letters whose time has come, in one pass.
create function private.deliver_due_letters() returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_row record;
  v_count integer := 0;
begin
  for v_row in
    with due as (
      update public.letters l
      set status = 'delivered', delivered_at = now(), updated_at = now()
      where l.trigger_kind = 'date' and l.status = 'sealed' and l.open_at <= now()
      returning l.id, l.couple_id, l.from_user
    )
    select * from due
  loop
    perform private.emit(v_row.couple_id, v_row.from_user, 'letter_delivered', 'letter', v_row.id, '{}'::jsonb);
    v_count := v_count + 1;
  end loop;
  return v_count;
end
$$;
revoke execute on function private.deliver_due_letters() from public, anon, authenticated;

-- A feeling the receiver shares delivers the oldest sealed mood letter that waits for it (one per share).
-- Runs on insert into `moods`, which `set_mood` does, so the feeling and its letter are one transaction.
create function private.deliver_mood_letter() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_letter public.letters;
begin
  select l.* into v_letter
  from public.letters l
  where l.couple_id = new.couple_id
    and l.to_user = new.user_id
    and l.status = 'sealed'
    and l.trigger_kind = 'mood'
    and new.mood = any (l.trigger_moods)
  order by l.sealed_at, l.created_at
  limit 1
  for update skip locked;
  if found then
    perform private.deliver_letter(v_letter, false);
  end if;
  return new;
end
$$;
revoke execute on function private.deliver_mood_letter() from public, anon, authenticated;

create trigger moods_deliver_letter after insert on public.moods
  for each row execute function private.deliver_mood_letter();

-- Functions ---------------------------------------------------------------------------------------------------------

-- A new draft: the sender writes it for the partner. The occasion sets the delivery (D-160): date and anniversary by a
-- time, feel_sad / miss_me / cant_sleep when the receiver shares the matching mood, anytime at once.
create function public.create_letter_draft(
  p_occasion text,
  p_title text,
  p_body text,
  p_open_at timestamptz default null
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_title text := btrim(coalesce(p_title, ''));
  v_body text := btrim(coalesce(p_body, ''));
  v_trigger text;
  v_moods text[] := '{}';
  v_id uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_partner := private.partner_id(v_couple);
  if v_partner is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;

  case p_occasion
    when 'date', 'anniversary' then v_trigger := 'date';
    when 'feel_sad' then v_trigger := 'mood'; v_moods := array['sad', 'bad_day'];
    when 'miss_me' then v_trigger := 'mood'; v_moods := array['miss_you'];
    when 'cant_sleep' then v_trigger := 'mood'; v_moods := array['cant_sleep'];
    when 'anytime' then v_trigger := 'anytime';
    else raise exception 'FLOVE:INVALID:occasion';
  end case;
  if char_length(v_title) not between 1 and 80 then
    raise exception 'FLOVE:INVALID:title';
  end if;
  if char_length(v_body) not between 1 and 5000 then
    raise exception 'FLOVE:INVALID:body';
  end if;
  if v_trigger = 'date' and (p_open_at is null or p_open_at <= now()) then
    raise exception 'FLOVE:INVALID:open_at';
  end if;

  insert into public.letters (couple_id, from_user, to_user, title, occasion, trigger_kind, open_at, trigger_moods)
  values (v_couple, v_me, v_partner, v_title, p_occasion, v_trigger,
          case when v_trigger = 'date' then p_open_at else null end, v_moods)
  returning id into v_id;
  insert into public.letter_bodies (letter_id, body) values (v_id, v_body);
  return v_id;
end
$$;

-- Edits a draft: title, body, the time (date letters) and the photo. Only the sender, only before sealing.
-- The photo object must be in this couple's `letters` folder and uploaded already; a photo needs premium.
create function public.update_letter_draft(
  p_letter uuid,
  p_title text,
  p_body text,
  p_open_at timestamptz default null,
  p_photo_path text default null
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.letters;
  v_title text := btrim(coalesce(p_title, ''));
  v_body text := btrim(coalesce(p_body, ''));
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select l.* into v_row from public.letters l where l.id = p_letter and l.couple_id = v_couple;
  if not found or v_row.from_user <> v_me then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.status <> 'draft' then
    raise exception 'FLOVE:CONFLICT';
  end if;
  if char_length(v_title) not between 1 and 80 then
    raise exception 'FLOVE:INVALID:title';
  end if;
  if char_length(v_body) not between 1 and 5000 then
    raise exception 'FLOVE:INVALID:body';
  end if;
  if v_row.trigger_kind = 'date' and (p_open_at is null or p_open_at <= now()) then
    raise exception 'FLOVE:INVALID:open_at';
  end if;
  if p_photo_path is not null then
    if not public.is_premium(v_couple) then
      raise exception 'FLOVE:PREMIUM_REQUIRED';
    end if;
    if char_length(p_photo_path) > 300 or left(p_photo_path, char_length(v_couple::text) + 9) <> v_couple::text || '/letters/'
       or char_length(p_photo_path) = char_length(v_couple::text) + 9 then
      raise exception 'FLOVE:INVALID:path';
    end if;
    if not exists (select 1 from storage.objects o where o.bucket_id = 'couple-media' and o.name = p_photo_path) then
      raise exception 'FLOVE:INVALID:photo';
    end if;
  end if;

  update public.letters
  set title = v_title,
      open_at = case when trigger_kind = 'date' then p_open_at else null end,
      updated_at = now()
  where id = p_letter;
  update public.letter_bodies
  set body = v_body,
      photo_path = coalesce(p_photo_path, photo_path)
  where letter_id = p_letter;
end
$$;

-- Seals a draft. Free couples may have three sealed letters waiting per sender and no photos; premium is unlimited.
-- An `anytime` letter is delivered at once (nothing waits for it). Emits letter_sealed or letter_delivered.
create function public.seal_letter(p_letter uuid) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.letters;
  v_premium boolean;
  v_photo text;
  v_waiting int;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  -- the couple row serialises the limit check with other writers of this couple
  perform 1 from public.couples where id = v_couple for update;
  select l.* into v_row from public.letters l where l.id = p_letter and l.couple_id = v_couple;
  if not found or v_row.from_user <> v_me then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.status <> 'draft' then
    raise exception 'FLOVE:CONFLICT';
  end if;

  v_premium := public.is_premium(v_couple);
  select b.photo_path into v_photo from public.letter_bodies b where b.letter_id = p_letter;
  if v_photo is not null and not v_premium then
    raise exception 'FLOVE:PREMIUM_REQUIRED';
  end if;
  if v_row.trigger_kind = 'date' and (v_row.open_at is null or v_row.open_at <= now()) then
    raise exception 'FLOVE:INVALID:open_at';
  end if;

  if v_row.trigger_kind = 'anytime' then
    update public.letters set status = 'delivered', sealed_at = now(), delivered_at = now(), updated_at = now()
    where id = p_letter;
    perform private.emit(v_couple, v_me, 'letter_delivered', 'letter', p_letter, '{}'::jsonb);
    return jsonb_build_object('id', p_letter, 'status', 'delivered');
  end if;

  if not v_premium then
    select count(*)::int into v_waiting from public.letters l
    where l.from_user = v_me and l.status = 'sealed';
    if v_waiting >= 3 then
      raise exception 'FLOVE:LIMIT_REACHED:sealed_letters';
    end if;
  end if;

  update public.letters set status = 'sealed', sealed_at = now(), updated_at = now() where id = p_letter;
  perform private.emit(v_couple, v_me, 'letter_sealed', 'letter', p_letter, '{}'::jsonb);
  return jsonb_build_object('id', p_letter, 'status', 'sealed');
end
$$;

-- The receiver opens a delivered letter (once: the first open is `opened`, later calls change nothing). A date letter
-- whose time has come is delivered here first, silently, if the job has not run yet. Emits letter_opened.
create function public.open_letter(p_letter uuid) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.letters;
  v_opened timestamptz;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select l.* into v_row from public.letters l where l.id = p_letter and l.couple_id = v_couple for update;
  if not found or v_row.status = 'draft' then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.to_user <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;

  if v_row.status = 'sealed' then
    if v_row.trigger_kind = 'date' and v_row.open_at <= now() then
      perform private.deliver_letter(v_row, true);
      v_row.status := 'delivered';
    else
      raise exception 'FLOVE:CONFLICT';
    end if;
  end if;

  if v_row.status = 'delivered' then
    update public.letters set status = 'opened', opened_at = now(), updated_at = now() where id = p_letter;
    perform private.emit(v_couple, v_me, 'letter_opened', 'letter', p_letter, '{}'::jsonb);
  end if;

  select l.opened_at into v_opened from public.letters l where l.id = p_letter;
  return jsonb_build_object('id', p_letter, 'status', 'opened', 'opened_at', v_opened);
end
$$;

-- The Letters list: my couple's letters, newest first, without drafts I did not write. The body and photo are
-- not here (the receiver reads them from `letter_bodies` once the letter is open for them).
create function public.letter_list() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'id', l.id,
      'from_user', l.from_user,
      'to_user', l.to_user,
      'title', l.title,
      'occasion', l.occasion,
      'trigger_kind', l.trigger_kind,
      'open_at', l.open_at,
      'trigger_moods', to_jsonb(l.trigger_moods),
      'status', l.status,
      'sealed_at', l.sealed_at,
      'delivered_at', l.delivered_at,
      'opened_at', l.opened_at,
      'created_at', l.created_at
    ) order by l.created_at desc)
    from (
      select * from public.letters l
      where l.couple_id = v_couple and (l.from_user = v_me or l.status <> 'draft')
      order by l.created_at desc
      limit 500
    ) l
  ), '[]'::jsonb);
end
$$;

-- Schedule ----------------------------------------------------------------------------------------------------------
select cron.schedule('deliver-letters', '*/5 * * * *', $$select private.deliver_due_letters()$$);

-- Grants ------------------------------------------------------------------------------------------------------------
revoke execute on function public.create_letter_draft(text, text, text, timestamptz),
  public.update_letter_draft(uuid, text, text, timestamptz, text),
  public.seal_letter(uuid),
  public.open_letter(uuid),
  public.letter_list()
  from public, anon;
grant execute on function public.create_letter_draft(text, text, text, timestamptz),
  public.update_letter_draft(uuid, text, text, timestamptz, text),
  public.seal_letter(uuid),
  public.open_letter(uuid),
  public.letter_list()
  to authenticated;
