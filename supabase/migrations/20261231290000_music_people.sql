-- M21B: can this person's Spotify start a chosen song? (docs/design/14-music.md 5.6, 5.8)
-- Spotify's own kit on the phone answers it. The partner's app needs to know it before Guess the song and Listen together.

create table public.music_people (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  can_play boolean not null,
  checked_at timestamptz not null default now()
);
alter table public.music_people enable row level security;
revoke all on public.music_people from anon, authenticated;
grant select on public.music_people to authenticated;
create policy music_people_read on public.music_people for select to authenticated
  using (user_id = (select auth.uid()) or exists (
    select 1 from public.couple_members cm
    where cm.user_id = music_people.user_id and cm.left_at is null and cm.couple_id = (select private.my_couple_id())));

-- Null: Spotify was disconnected on my phone.
create function public.set_music_ability(p_can_play boolean) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  perform private.require_couple();
  if p_can_play is null then
    delete from public.music_people m where m.user_id = v_me;
    return;
  end if;
  insert into public.music_people as m (user_id, can_play) values (v_me, p_can_play)
  on conflict (user_id) do update set can_play = excluded.can_play, checked_at = now();
end
$$;

-- It was told to that partner only: the next one hears it when Spotify connects again.
create function private.forget_music_person() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  delete from public.music_people m where m.user_id = new.user_id;
  return null;
end
$$;
create trigger couple_members_forget_music after update of left_at on public.couple_members
  for each row when (old.left_at is null and new.left_at is not null) execute function private.forget_music_person();

alter function private.export_own_extras(uuid) rename to export_own_extras_m21a;
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.export_own_extras_m21a(p_couple) || jsonb_build_object('my_spotify_can_start_songs', (
    select jsonb_build_object('yes', m.can_play, 'at', m.checked_at)
    from public.music_people m where m.user_id = auth.uid() and p_couple = private.my_couple_id()))
$$;

-- Test partner: its Spotify can start songs, or can't; every tap changes it. Not part of "Do everything".
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m21a;
create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
begin
  if p_action = 'toggle_can_play' then
    perform public.set_music_ability(not coalesce((select m.can_play from public.music_people m where m.user_id = p_bot), false));
    return jsonb_build_object('action', p_action, 'result', 'ok');
  end if;
  return private.dev_run_action_m21a(p_caller, p_bot, p_action, p_args);
end
$$;

revoke execute on function public.set_music_ability(boolean) from public, anon;
grant execute on function public.set_music_ability(boolean) to authenticated;
revoke execute on function
  private.forget_music_person(), private.export_own_extras_m21a(uuid), private.dev_run_action(uuid, uuid, text, jsonb)
  from public, anon, authenticated;
-- the export runs as the reader and needs it
revoke execute on function private.export_own_extras(uuid) from public, anon;
grant execute on function private.export_own_extras(uuid) to authenticated;
