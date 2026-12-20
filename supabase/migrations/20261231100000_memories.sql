-- M11: Memories (docs/plan/M11-memories.md, docs/design/02-backend.md section 4.7).
-- Both partners read everything. The creator edits a memory and its photos; each partner writes only their own side.
-- Writes go through functions (limits, feed events, the creator rule), so the tables are select-only for clients.
-- Photo files live in `couple-media/{couple_id}/memories/{memory_id}/`; the app uploads them and then calls
-- add_memory_photo, which checks that the object exists.

create table public.memories (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  created_by uuid not null references public.profiles (id) on delete cascade,
  title text not null check (char_length(title) between 1 and 80),
  happened_on date not null,
  place_name text check (place_name is null or char_length(place_name) between 1 and 80),
  lat double precision check (lat is null or lat between -90 and 90),
  lng double precision check (lng is null or lng between -180 and 180),
  cover_photo_id uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index memories_couple_happened_idx on public.memories (couple_id, happened_on desc);

create table public.memory_photos (
  id uuid primary key default gen_random_uuid(),
  memory_id uuid not null references public.memories (id) on delete cascade,
  couple_id uuid not null references public.couples (id) on delete cascade,
  path text not null unique check (char_length(path) between 1 and 300),
  width int not null check (width between 1 and 10000),
  height int not null check (height between 1 and 10000),
  position int not null check (position >= 0),
  created_at timestamptz not null default now()
);
create index memory_photos_memory_position_idx on public.memory_photos (memory_id, position);

alter table public.memories
  add constraint memories_cover_photo_fk foreign key (cover_photo_id)
  references public.memory_photos (id) on delete set null;

create table public.memory_sides (
  memory_id uuid not null references public.memories (id) on delete cascade,
  couple_id uuid not null references public.couples (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  body text not null check (char_length(body) between 1 and 2000),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key (memory_id, user_id)
);

alter table public.memories enable row level security;
alter table public.memory_photos enable row level security;
alter table public.memory_sides enable row level security;

revoke all on public.memories, public.memory_photos, public.memory_sides from anon, authenticated;
grant select on public.memories, public.memory_photos, public.memory_sides to authenticated;

create policy memories_select_member on public.memories for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy memory_photos_select_member on public.memory_photos for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy memory_sides_select_member on public.memory_sides for select to authenticated
  using (couple_id = (select private.my_couple_id()));

-- Storage: members read and write their couple's folder (from M04). Only the uploader may delete an object
-- (02-backend.md 4.7), so a partner cannot remove the other's photos from storage.
drop policy if exists couple_media_delete_member on storage.objects;
create policy couple_media_delete_uploader on storage.objects for delete to authenticated
  using (
    bucket_id = 'couple-media'
    and owner = (select auth.uid())
    and (storage.foldername(name))[1] = (select private.my_couple_id())::text
  );

-- Push: a new memory and a partner's side push; a photo does not (it shows in the feed only).
alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('memory_created', 'notif_memory_created_title', 'notif_memory_created_body', 'memory', true),
  ('memory_side_added', 'notif_memory_side_added_title', 'notif_memory_side_added_body', 'memory', true);

-- Helpers ----------------------------------------------------------------------------------------------------

-- Photos per memory: 10 for free couples, 30 with premium.
create function private.memory_photo_limit(couple uuid) returns int
language sql stable set search_path = ''
as $$
  select case when public.is_premium(couple) then 30 else 10 end
$$;
revoke execute on function private.memory_photo_limit(uuid) from public, anon, authenticated;

-- Functions --------------------------------------------------------------------------------------------------

-- A new memory. The day defaults to today in the couple's time zone; the creator may write the first side at once.
create function public.create_memory(
  p_title text,
  p_happened_on date default null,
  p_place_name text default null,
  p_side_body text default null
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_title text := btrim(coalesce(p_title, ''));
  v_place text := nullif(btrim(coalesce(p_place_name, '')), '');
  v_side text := nullif(btrim(coalesce(p_side_body, '')), '');
  v_today date;
  v_day date;
  v_id uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if char_length(v_title) not between 1 and 80 then
    raise exception 'FLOVE:INVALID:title';
  end if;
  v_today := public.couple_today(v_couple);
  v_day := coalesce(p_happened_on, v_today);
  if v_day > v_today or v_day < date '1900-01-01' then
    raise exception 'FLOVE:INVALID:happened_on';
  end if;
  if v_place is not null and char_length(v_place) > 80 then
    raise exception 'FLOVE:INVALID:place_name';
  end if;
  if v_side is not null and char_length(v_side) > 2000 then
    raise exception 'FLOVE:INVALID:side_body';
  end if;

  insert into public.memories (couple_id, created_by, title, happened_on, place_name)
  values (v_couple, v_me, v_title, v_day, v_place)
  returning id into v_id;

  if v_side is not null then
    insert into public.memory_sides (memory_id, couple_id, user_id, body) values (v_id, v_couple, v_me, v_side);
  end if;

  perform private.emit(v_couple, v_me, 'memory_created', 'memory', v_id, jsonb_build_object('title', v_title));
  return v_id;
end
$$;

-- Title, day and place. Only the creator; the partner sees the change.
create function public.update_memory(
  p_memory uuid,
  p_title text,
  p_happened_on date,
  p_place_name text
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.memories;
  v_title text := btrim(coalesce(p_title, ''));
  v_place text := nullif(btrim(coalesce(p_place_name, '')), '');
  v_today date;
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
  if char_length(v_title) not between 1 and 80 then
    raise exception 'FLOVE:INVALID:title';
  end if;
  v_today := public.couple_today(v_couple);
  if p_happened_on is null or p_happened_on > v_today or p_happened_on < date '1900-01-01' then
    raise exception 'FLOVE:INVALID:happened_on';
  end if;
  if v_place is not null and char_length(v_place) > 80 then
    raise exception 'FLOVE:INVALID:place_name';
  end if;

  update public.memories
  set title = v_title, happened_on = p_happened_on, place_name = v_place, updated_at = now()
  where id = p_memory;
end
$$;

-- My side of a memory (upsert). The first side of mine emits memory_side_added; editing does not.
create function public.set_memory_side(p_memory uuid, p_body text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.memories;
  v_body text := btrim(coalesce(p_body, ''));
  v_first boolean;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select m.* into v_row from public.memories m where m.id = p_memory and m.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if char_length(v_body) not between 1 and 2000 then
    raise exception 'FLOVE:INVALID:body';
  end if;

  v_first := not exists (select 1 from public.memory_sides s where s.memory_id = p_memory and s.user_id = v_me);
  insert into public.memory_sides (memory_id, couple_id, user_id, body)
  values (p_memory, v_couple, v_me, v_body)
  on conflict (memory_id, user_id) do update set body = excluded.body, updated_at = now();

  if v_first then
    perform private.emit(v_couple, v_me, 'memory_side_added', 'memory', p_memory, jsonb_build_object('title', v_row.title));
  end if;
end
$$;

-- Adds a photo that the app has uploaded to `couple-media/{couple}/memories/{memory}/...`. Creator only.
-- Calling it again with the same path returns the existing photo (the upload worker may retry).
create function public.add_memory_photo(p_memory uuid, p_path text, p_width int, p_height int) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.memories;
  v_prefix text;
  v_id uuid;
  v_count int;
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

  select count(*)::int into v_count from public.memory_photos p where p.memory_id = p_memory;
  if v_count >= private.memory_photo_limit(v_couple) then
    raise exception 'FLOVE:LIMIT_REACHED:photos';
  end if;

  insert into public.memory_photos (memory_id, couple_id, path, width, height, position)
  values (p_memory, v_couple, p_path, p_width, p_height, v_count)
  returning id into v_id;

  update public.memories set cover_photo_id = v_id, updated_at = now()
  where id = p_memory and cover_photo_id is null;

  perform private.emit(v_couple, v_me, 'memory_photo_added', 'memory', p_memory, jsonb_build_object('title', v_row.title));
  return v_id;
end
$$;

-- Removes one photo. The app deletes the returned object from storage. Creator only.
create function public.remove_memory_photo(p_photo uuid) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row record;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select p.id, p.memory_id, p.path, m.created_by into v_row
  from public.memory_photos p
  join public.memories m on m.id = p.memory_id
  where p.id = p_photo and m.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_row.created_by <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;

  delete from public.memory_photos where id = p_photo;
  -- The cover fell back to null with the photo (on delete set null); the next photo takes its place.
  update public.memories
  set cover_photo_id = (select q.id from public.memory_photos q where q.memory_id = v_row.memory_id
                        order by q.position, q.created_at limit 1),
      updated_at = now()
  where id = v_row.memory_id and cover_photo_id is null;
  return v_row.path;
end
$$;

-- Deletes a memory with its sides and photo rows. Returns the storage paths of its photos; the app deletes those
-- objects (SQL cannot remove storage files). Creator only.
create function public.delete_memory(p_memory uuid) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.memories;
  v_paths jsonb;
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

  select coalesce(jsonb_agg(q.path order by q.position, q.created_at), '[]'::jsonb) into v_paths
  from public.memory_photos q where q.memory_id = p_memory;
  delete from public.memories where id = p_memory;
  return v_paths;
end
$$;

-- Every memory of my couple, newest day first: photos and both sides (RLS: members read everything).
create function public.list_memories() returns jsonb
language plpgsql stable set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  v_result jsonb;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select coalesce(jsonb_agg(x.memory order by x.happened_on desc, x.created_at desc), '[]'::jsonb) into v_result
  from (
    select m.happened_on, m.created_at, jsonb_build_object(
      'id', m.id,
      'title', m.title,
      'happened_on', m.happened_on,
      'place_name', m.place_name,
      'created_by', m.created_by,
      'cover_photo_id', m.cover_photo_id,
      'created_at', m.created_at,
      'updated_at', m.updated_at,
      'photos', coalesce((
        select jsonb_agg(jsonb_build_object('id', p.id, 'path', p.path, 'width', p.width, 'height', p.height,
                                            'position', p.position)
                         order by p.position, p.created_at)
        from public.memory_photos p where p.memory_id = m.id), '[]'::jsonb),
      'sides', coalesce((
        select jsonb_agg(jsonb_build_object('user_id', s.user_id, 'body', s.body, 'updated_at', s.updated_at))
        from public.memory_sides s where s.memory_id = m.id), '[]'::jsonb)
    ) as memory
    from public.memories m
    where m.couple_id = v_couple
    order by m.happened_on desc, m.created_at desc
    limit 500
  ) x;
  return v_result;
end
$$;

-- Memories of a couple from earlier years on the given couple day's month and day (up to five, newest first).
-- A memory from 29 February shows on 28 February in years without one (like the birthdays in 02-backend.md 4.9).
-- Takes the day as an argument so the rule can be tested on fixed dates; public.on_this_day passes today.
create function private.memories_on_this_day(p_couple uuid, p_today date) returns jsonb
language plpgsql stable set search_path = ''
as $$
declare
  v_year int := extract(year from p_today)::int;
  v_leap boolean := (extract(year from p_today)::int % 4 = 0
                     and (extract(year from p_today)::int % 100 <> 0 or extract(year from p_today)::int % 400 = 0));
  v_result jsonb;
begin
  select coalesce(jsonb_agg(x.item order by x.happened_on desc), '[]'::jsonb) into v_result
  from (
    select m.happened_on, jsonb_build_object(
      'id', m.id,
      'title', m.title,
      'happened_on', m.happened_on,
      'place_name', m.place_name,
      'cover_path', (select p.path from public.memory_photos p where p.id = m.cover_photo_id),
      'years_ago', v_year - extract(year from m.happened_on)::int
    ) as item
    from public.memories m
    where m.couple_id = p_couple
      and extract(year from m.happened_on)::int < v_year
      and (
        to_char(m.happened_on, 'MM-DD') = to_char(p_today, 'MM-DD')
        or (not v_leap and to_char(p_today, 'MM-DD') = '02-28' and to_char(m.happened_on, 'MM-DD') = '02-29')
      )
    order by m.happened_on desc
    limit 5
  ) x;
  return v_result;
end
$$;
revoke execute on function private.memories_on_this_day(uuid, date) from public, anon, authenticated;

create function public.on_this_day() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  return private.memories_on_this_day(v_couple, public.couple_today(v_couple));
end
$$;

revoke execute on function public.create_memory(text, date, text, text), public.update_memory(uuid, text, date, text),
  public.set_memory_side(uuid, text), public.add_memory_photo(uuid, text, int, int), public.remove_memory_photo(uuid),
  public.delete_memory(uuid), public.list_memories(), public.on_this_day()
  from public, anon;
grant execute on function public.create_memory(text, date, text, text), public.update_memory(uuid, text, date, text),
  public.set_memory_side(uuid, text), public.add_memory_photo(uuid, text, int, int), public.remove_memory_photo(uuid),
  public.delete_memory(uuid), public.list_memories(), public.on_this_day()
  to authenticated;
