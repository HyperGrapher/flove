-- M11 review fixes (docs/reviews/review-M11-2026-12-20.md). 20261231100000_memories.sql is already deployed, so this
-- only replaces functions and policies.
--   L1  storage: only the uploader updates an object; a memory's folder takes new files only from its creator
--   L2  add_memory_photo: the next position is max + 1, so positions stay unique after a removal
--   M6  add_memory_photo: one feed row per photo batch (none within 30 minutes of the memory's creation or of the
--       actor's last photo row for it)
--   M2  ask_memory_side: asks the partner for their side, with its own push and feed row (not the nudge)

-- L1: update is the uploader's only (like delete). Insert into `{couple}/memories/{memory}/` only for the memory's
-- creator; a tester may also upload for the Test partner's memories (the bot cannot upload from a phone).
create function private.can_upload_memory_object(p_name text) returns boolean
language sql stable security definer set search_path = ''
as $$
  select case
    when (storage.foldername(p_name))[2] is distinct from 'memories' then true
    else exists (
      select 1 from public.memories m
      where m.id::text = (storage.foldername(p_name))[3]
        and m.couple_id::text = (storage.foldername(p_name))[1]
        and (
          m.created_by = (select auth.uid())
          or coalesce((select p.is_tester from public.profiles p where p.id = (select auth.uid())), false)
        )
    )
  end
$$;
revoke execute on function private.can_upload_memory_object(text) from public, anon;
grant execute on function private.can_upload_memory_object(text) to authenticated;

drop policy if exists couple_media_insert_member on storage.objects;
create policy couple_media_insert_member on storage.objects for insert to authenticated
  with check (
    bucket_id = 'couple-media'
    and (storage.foldername(name))[1] = (select private.my_couple_id())::text
    and (select private.can_upload_memory_object(name))
  );

drop policy if exists couple_media_update_member on storage.objects;
create policy couple_media_update_uploader on storage.objects for update to authenticated
  using (
    bucket_id = 'couple-media'
    and owner = (select auth.uid())
    and (storage.foldername(name))[1] = (select private.my_couple_id())::text
  )
  with check (
    bucket_id = 'couple-media'
    and owner = (select auth.uid())
    and (storage.foldername(name))[1] = (select private.my_couple_id())::text
  );

-- L2 + M6: same signature and rules as before; the position and the event change.
create or replace function public.add_memory_photo(p_memory uuid, p_path text, p_width int, p_height int) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.memories;
  v_prefix text;
  v_id uuid;
  v_count int;
  v_next int;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select m.* into v_row from public.memories m where m.id = p_memory and m.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.created_by <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;

  select p.id into v_id from public.memory_photos p where p.memory_id = p_memory and p.path = p_path;
  if found then
    return v_id;
  end if;

  v_prefix := v_couple::text || '/memories/' || p_memory::text || '/';
  if p_path is null or char_length(p_path) > 300 or left(p_path, char_length(v_prefix)) <> v_prefix
     or char_length(p_path) = char_length(v_prefix) then
    raise exception 'FLOVE:INVALID:path';
  end if;
  if p_width is null or p_height is null or p_width not between 1 and 10000 or p_height not between 1 and 10000 then
    raise exception 'FLOVE:INVALID:size';
  end if;
  if not exists (select 1 from storage.objects o where o.bucket_id = 'couple-media' and o.name = p_path) then
    raise exception 'FLOVE:INVALID:photo';
  end if;

  select count(*)::int, coalesce(max(p.position), -1) + 1 into v_count, v_next
  from public.memory_photos p where p.memory_id = p_memory;
  if v_count >= private.memory_photo_limit(v_couple) then
    raise exception 'FLOVE:LIMIT_REACHED:photos';
  end if;

  insert into public.memory_photos (memory_id, couple_id, path, width, height, position)
  values (p_memory, v_couple, p_path, p_width, p_height, v_next)
  returning id into v_id;

  update public.memories set cover_photo_id = v_id, updated_at = now()
  where id = p_memory and cover_photo_id is null;

  -- One feed row per batch: photos added right after the memory was created, or right after another photo row of
  -- mine for it, are covered by that row.
  if not exists (
    select 1 from public.feed_events e
    where e.couple_id = v_couple and e.actor_id = v_me and e.subject_id = p_memory
      and e.type in ('memory_created', 'memory_photo_added')
      and e.created_at > now() - interval '30 minutes'
  ) then
    perform private.emit(v_couple, v_me, 'memory_photo_added', 'memory', p_memory, jsonb_build_object('title', v_row.title));
  end if;
  return v_id;
end
$$;

-- M2: "Ask {partner}" for their side of a memory. Only while the partner has no side on it, at most once per memory
-- per 12 hours. Its own push and feed row; it does not count against the nudges.
create function public.ask_memory_side(p_memory uuid) returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_row public.memories;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_partner := private.partner_id(v_couple);
  if v_partner is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select m.* into v_row from public.memories m where m.id = p_memory and m.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform 1 from public.couples where id = v_couple for update;
  if exists (select 1 from public.memory_sides s where s.memory_id = p_memory and s.user_id = v_partner) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  if exists (
    select 1 from public.feed_events e
    where e.couple_id = v_couple and e.actor_id = v_me and e.type = 'memory_side_asked' and e.subject_id = p_memory
      and e.created_at > now() - interval '12 hours'
  ) then
    raise exception 'FLOVE:LIMIT_REACHED:ask_pace';
  end if;
  perform private.emit(v_couple, v_me, 'memory_side_asked', 'memory', p_memory, jsonb_build_object('title', v_row.title));
  return true;
end
$$;
revoke execute on function public.ask_memory_side(uuid) from public, anon;
grant execute on function public.ask_memory_side(uuid) to authenticated;

-- The ask opens the memory. The title travels in the push arguments (see enqueue_push below).
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('memory_side_asked', 'notif_memory_side_asked_title', 'notif_memory_side_asked_body', 'memory', true);

-- The push arguments carry the memory's title for memory_side_asked. Everything else is as in 20261228100000.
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
