-- M12 review fixes (docs/reviews/review-M12-2026-12-21.md). 20261231110000_letters.sql is already deployed, so this
-- only replaces and adds functions.
--   M1  update_letter_draft: `p_clear_photo` removes a draft's photo (a null path meant "keep it")
--   M7  update_letter_draft: a new photo object must be the caller's own and not used by another letter
--   L11 a replaced or removed photo object is deleted by the app through the Storage API (Supabase blocks DELETE on
--       storage.objects from SQL; the uploader may delete, see couple_media_delete_uploader)
--   M8  delete_letter_draft: the sender deletes a draft (row and body) and gets the photo path back, so the app can
--       delete the object
--   D-157 / L10  seal_letter: a free sender keeps at most three letters the partner has not opened (sealed or
--        delivered, "any time" letters included), counted in this couple only; the check runs before any branch

drop function public.update_letter_draft(uuid, text, text, timestamptz, text);

create function public.update_letter_draft(
  p_letter uuid,
  p_title text,
  p_body text,
  p_open_at timestamptz default null,
  p_photo_path text default null,
  p_clear_photo boolean default false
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
    -- M7: the object must be one the caller uploaded, and no other letter may already point at it
    if not exists (
      select 1 from storage.objects o
      where o.bucket_id = 'couple-media' and o.name = p_photo_path and o.owner = v_me
    ) or exists (
      select 1 from public.letter_bodies b where b.photo_path = p_photo_path and b.letter_id <> p_letter
    ) then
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
      photo_path = case when p_clear_photo and p_photo_path is null then null else coalesce(p_photo_path, photo_path) end
  where letter_id = p_letter;
end
$$;

-- M8: the sender deletes a draft; a sealed, delivered or opened letter stays.
create function public.delete_letter_draft(p_letter uuid) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.letters;
  v_photo text;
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
  select b.photo_path into v_photo from public.letter_bodies b where b.letter_id = p_letter;
  delete from public.letters where id = p_letter; -- the body goes with it (on delete cascade)
  return v_photo;
end
$$;

-- D-157 (decided by Burak on 2026-12-21): a free sender may have at most three letters the partner has not opened yet,
-- "any time" letters included. L10: only this couple's letters count.
create or replace function public.seal_letter(p_letter uuid) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_row public.letters;
  v_premium boolean;
  v_photo text;
  v_unopened int;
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

  if not v_premium then
    select count(*)::int into v_unopened from public.letters l
    where l.from_user = v_me and l.couple_id = v_couple and l.status in ('sealed', 'delivered');
    if v_unopened >= 3 then
      raise exception 'FLOVE:LIMIT_REACHED:sealed_letters';
    end if;
  end if;

  if v_row.trigger_kind = 'anytime' then
    update public.letters set status = 'delivered', sealed_at = now(), delivered_at = now(), updated_at = now()
    where id = p_letter;
    perform private.emit(v_couple, v_me, 'letter_delivered', 'letter', p_letter, '{}'::jsonb);
    return jsonb_build_object('id', p_letter, 'status', 'delivered');
  end if;

  update public.letters set status = 'sealed', sealed_at = now(), updated_at = now() where id = p_letter;
  perform private.emit(v_couple, v_me, 'letter_sealed', 'letter', p_letter, '{}'::jsonb);
  return jsonb_build_object('id', p_letter, 'status', 'sealed');
end
$$;

revoke execute on function public.update_letter_draft(uuid, text, text, timestamptz, text, boolean),
  public.delete_letter_draft(uuid)
  from public, anon;
grant execute on function public.update_letter_draft(uuid, text, text, timestamptz, text, boolean),
  public.delete_letter_draft(uuid)
  to authenticated;
