-- M04: pairing, onboarding progress, avatar storage (docs/plan/M04-onboarding-and-pairing.md).

-- The start date is kept on the profile until pairing, then copied to the couple.
alter table public.profiles add column together_since date;

-- Failed code lookups, for the rate limit (10 per user per hour).
create table private.invite_attempts (
  id bigint generated always as identity primary key,
  user_id uuid not null references public.profiles (id) on delete cascade,
  attempted_at timestamptz not null default now()
);
create index invite_attempts_user_idx on private.invite_attempts (user_id, attempted_at desc);
revoke all on private.invite_attempts from public, anon, authenticated;

-- A cryptographically random code from the alphabet without 0 O 1 I L (31 characters).
-- Bytes of 248 or more are skipped so that every character is equally likely.
create function private.generate_invite_code() returns text
language plpgsql volatile set search_path = ''
as $$
declare
  c_alphabet constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
  v_code text := '';
  v_bytes bytea;
  v_byte int;
  i int;
begin
  while char_length(v_code) < 6 loop
    v_bytes := extensions.gen_random_bytes(12);
    for i in 0 .. 11 loop
      v_byte := get_byte(v_bytes, i);
      if v_byte < 248 and char_length(v_code) < 6 then
        v_code := v_code || substr(c_alphabet, (v_byte % 31) + 1, 1);
      end if;
    end loop;
  end loop;
  return v_code;
end
$$;
revoke execute on function private.generate_invite_code() from public, anon, authenticated;

create function private.normalize_invite_code(code text) returns text
language sql immutable set search_path = ''
as $$ select upper(regexp_replace(coalesce(code, ''), '\s', '', 'g')) $$;
revoke execute on function private.normalize_invite_code(text) from public, anon, authenticated;

-- Shared by preview and accept. Returns the invite row id (the code) or an error name; rate limited.
-- Counted failures are returned, not raised: a raised error would roll back the attempt that was just recorded.
create function private.check_invite(p_code text, p_me uuid, out o_error text, out o_code text, out o_creator uuid)
language plpgsql security definer set search_path = ''
as $$
declare
  v_failed int;
  v_invite public.pair_invites;
begin
  select count(*) into v_failed from private.invite_attempts
  where user_id = p_me and attempted_at > now() - interval '1 hour';
  if v_failed >= 10 then
    raise exception 'FLOVE:TOO_MANY_ATTEMPTS';
  end if;

  select * into v_invite from public.pair_invites where code = private.normalize_invite_code(p_code) for update;
  if not found then
    o_error := 'INVITE_INVALID';
  elsif v_invite.created_by = p_me then
    raise exception 'FLOVE:OWN_INVITE';
  elsif v_invite.used_by is not null then
    o_error := 'INVITE_USED';
  elsif v_invite.expires_at <= now() then
    o_error := 'INVITE_EXPIRED';
  elsif exists (select 1 from public.couple_members cm
                join public.couples c on c.id = cm.couple_id and c.status = 'active'
                where cm.user_id = v_invite.created_by and cm.left_at is null) then
    -- the inviter paired with someone else in the meantime
    o_error := 'INVITE_USED';
  end if;

  o_code := v_invite.code;
  o_creator := v_invite.created_by;
  if o_error is not null then
    insert into private.invite_attempts (user_id) values (p_me);
  end if;
end
$$;
revoke execute on function private.check_invite(text, uuid) from public, anon, authenticated;

create function private.require_user() returns uuid
language plpgsql stable set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
begin
  if v_me is null then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  return v_me;
end
$$;
revoke execute on function private.require_user() from public, anon, authenticated;
grant execute on function private.require_user() to authenticated;

-- Public functions -------------------------------------------------------------------------------

-- My open code, or a fresh one. Older open codes of mine are cancelled.
create function public.create_invite() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_code text;
  v_expires timestamptz;
begin
  if private.my_couple_id() is not null then
    raise exception 'FLOVE:ALREADY_PAIRED';
  end if;
  delete from public.pair_invites where created_by = v_me and used_by is null;
  loop
    v_code := private.generate_invite_code();
    begin
      insert into public.pair_invites (code, created_by) values (v_code, v_me) returning expires_at into v_expires;
      exit;
    exception when unique_violation then
      -- a collision with an existing code: draw again
    end;
  end loop;
  return jsonb_build_object('code', v_code, 'expires_at', v_expires);
end
$$;

-- Who owns this code? For the "Pair with Deniz?" confirmation.
create function public.preview_invite(code text) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_error text;
  v_code text;
  v_creator uuid;
  v_profile public.profiles;
begin
  if private.my_couple_id() is not null then
    raise exception 'FLOVE:ALREADY_PAIRED';
  end if;
  select o_error, o_creator into v_error, v_creator from private.check_invite(code, v_me);
  if v_error is not null then
    return jsonb_build_object('error', v_error);
  end if;
  select * into v_profile from public.profiles where id = v_creator;
  return jsonb_build_object('display_name', v_profile.display_name, 'avatar_path', v_profile.avatar_path);
end
$$;

create function public.accept_invite(code text) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_error text;
  v_code text;
  v_creator uuid;
  v_inviter public.profiles;
  v_mine public.profiles;
  v_couple uuid;
begin
  if private.my_couple_id() is not null then
    raise exception 'FLOVE:ALREADY_PAIRED';
  end if;
  select o_error, o_code, o_creator into v_error, v_code, v_creator from private.check_invite(code, v_me);
  if v_error is not null then
    return jsonb_build_object('error', v_error);
  end if;

  select * into v_inviter from public.profiles where id = v_creator;
  select * into v_mine from public.profiles where id = v_me;

  insert into public.couples (timezone, together_since)
  values (v_inviter.timezone, coalesce(v_inviter.together_since, v_mine.together_since))
  returning id into v_couple;
  insert into public.couple_members (couple_id, user_id) values (v_couple, v_inviter.id), (v_couple, v_me);

  update public.pair_invites set used_by = v_me, used_at = now() where pair_invites.code = v_code;
  -- Neither of us needs another open code now.
  delete from public.pair_invites where created_by in (v_inviter.id, v_me) and used_by is null;
  -- Pairing completes onboarding for both (the inviter may still be on the last step).
  update public.profiles set onboarding_step = greatest(onboarding_step, 4) where id in (v_inviter.id, v_me);

  perform private.emit(v_couple, v_me, 'paired', 'couple', v_couple);
  return jsonb_build_object('couple_id', v_couple);
end
$$;

create function public.unpair() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid;
begin
  perform private.require_user();
  v_couple := private.my_couple_id();
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  update public.couple_members set left_at = now() where couple_id = v_couple and left_at is null;
  update public.couples set status = 'ended', ended_at = now() where id = v_couple;
end
$$;

-- Onboarding progress only moves forward: going back in the UI must not lose what was saved.
create function public.set_onboarding_step(step int) returns int
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_step int;
begin
  if step is null or step < 0 or step > 4 then
    raise exception 'FLOVE:INVALID:step';
  end if;
  update public.profiles set onboarding_step = greatest(onboarding_step, step) where id = v_me
  returning onboarding_step into v_step;
  return v_step;
end
$$;

create function public.set_together_since(day date) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  if day is not null and (day > current_date + 1 or day < date '1900-01-01') then
    raise exception 'FLOVE:INVALID:day';
  end if;
  update public.profiles set together_since = day where id = v_me;
  -- already paired: the shared date follows, unless the partner set one first
  update public.couples set together_since = day
  where id = private.my_couple_id() and (together_since is null or day is not null);
end
$$;

revoke execute on function public.create_invite(), public.preview_invite(text), public.accept_invite(text),
  public.unpair(), public.set_onboarding_step(int), public.set_together_since(date) from public, anon;
grant execute on function public.create_invite(), public.preview_invite(text), public.accept_invite(text),
  public.unpair(), public.set_onboarding_step(int), public.set_together_since(date) to authenticated;

-- Realtime: the inviter's phone learns that a partner joined (the client filters on its own user id).
alter publication supabase_realtime add table public.couple_members;

-- Policies run as the caller, who may not read other people's invites: ask through a definer function.
create function private.has_open_invite(owner_folder text) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.pair_invites i
    where i.created_by::text = owner_folder and i.used_by is null and i.expires_at > now()
  )
$$;
revoke execute on function private.has_open_invite(text) from public, anon;
grant execute on function private.has_open_invite(text) to authenticated;

-- Storage ----------------------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatars', 'avatars', false, 2097152, array['image/webp', 'image/jpeg', 'image/png']),
       ('couple-media', 'couple-media', false, 20971520, array['image/webp', 'image/jpeg', 'image/png'])
on conflict (id) do nothing;

-- avatars/{user_id}/{uuid}.webp: the owner writes; my partner reads; so does anyone holding the path of
-- somebody with an open invite (the path is only revealed by preview_invite, which is rate limited).
create policy avatars_insert_own on storage.objects for insert to authenticated
  with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy avatars_update_own on storage.objects for update to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = (select auth.uid())::text)
  with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy avatars_delete_own on storage.objects for delete to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy avatars_select_own_partner_or_inviter on storage.objects for select to authenticated
  using (
    bucket_id = 'avatars'
    and (
      (storage.foldername(name))[1] = (select auth.uid())::text
      or (storage.foldername(name))[1] = (select private.partner_id((select private.my_couple_id())))::text
      or (select private.has_open_invite((storage.foldername(name))[1]))
    )
  );

-- couple-media/{couple_id}/...: members of that couple read and write (used from M11 on).
create policy couple_media_select_member on storage.objects for select to authenticated
  using (bucket_id = 'couple-media' and (storage.foldername(name))[1] = (select private.my_couple_id())::text);
create policy couple_media_insert_member on storage.objects for insert to authenticated
  with check (bucket_id = 'couple-media' and (storage.foldername(name))[1] = (select private.my_couple_id())::text);
create policy couple_media_update_member on storage.objects for update to authenticated
  using (bucket_id = 'couple-media' and (storage.foldername(name))[1] = (select private.my_couple_id())::text)
  with check (bucket_id = 'couple-media' and (storage.foldername(name))[1] = (select private.my_couple_id())::text);
create policy couple_media_delete_member on storage.objects for delete to authenticated
  using (bucket_id = 'couple-media' and (storage.foldername(name))[1] = (select private.my_couple_id())::text);
