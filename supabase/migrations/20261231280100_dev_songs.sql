-- M21A: the Test partner bot and songs (docs/plan/M04a-solo-testing.md). It shares real, well-known tracks, one per service, so
-- the lookup is tried too: the app looks up a song without a track row when it shows it.
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m20;
alter function private.dev_pending_actions(uuid, uuid) rename to dev_pending_actions_m20;

create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  -- Spotify and YouTube Music in turn
  v_n int;
  v_song uuid;
begin
  case p_action
    when 'share_song' then
      select count(*)::int into v_n from public.songs s where s.couple_id = v_couple and s.shared_by = p_bot;
      if v_n % 2 = 0 then
        perform public.share_song('spotify', '4cOdK2wGLETKBW3PvgPWqT', 'Never Gonna Give You Up', 'Rick Astley', 'This one is for you.', true);
      else
        perform public.share_song('youtube', 'fJ9rUzIMcZQ', 'Bohemian Rhapsody', 'Queen', null, false);
      end if;
      return jsonb_build_object('action', p_action, 'result', 'ok');

    -- the two take turns, so every tap changes it
    when 'set_moment_song' then
      if exists (select 1 from public.moment_songs m where m.user_id = p_bot and m.couple_id = v_couple and m.service = 'spotify') then
        perform public.set_moment_song('youtube', 'fJ9rUzIMcZQ', 'Bohemian Rhapsody', 'Queen', null, 'picked');
      else
        perform public.set_moment_song('spotify', '4cOdK2wGLETKBW3PvgPWqT', 'Never Gonna Give You Up', 'Rick Astley', 'For your bus ride.', 'spotify_now');
      end if;
      return jsonb_build_object('action', p_action, 'result', 'ok');

    when 'react_song' then
      select s.id into v_song from public.songs s
      where s.couple_id = v_couple and s.shared_by = p_caller
        and not exists (select 1 from public.song_reactions r where r.song_id = s.id and r.user_id = p_bot)
      order by s.created_at desc limit 1;
      if v_song is null then
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      perform public.react_song(v_song, 'fire');
      return jsonb_build_object('action', p_action, 'result', 'ok');

    else
      return private.dev_run_action_m20(p_caller, p_bot, p_action, p_args);
  end case;
end
$$;

-- Picks once a day, puts one up when it has none, and reacts to my newest song.
create function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language plpgsql set search_path = ''
as $$
declare
  v_actions text[] := private.dev_pending_actions_m20(p_caller, p_bot);
  v_couple uuid := private.my_couple_id();
begin
  if not exists (select 1 from public.songs s where s.couple_id = v_couple and s.shared_by = p_bot
                 and private.couple_day_at(v_couple, s.created_at) = public.couple_today(v_couple)) then
    v_actions := array_append(v_actions, 'share_song');
  end if;
  if not exists (select 1 from public.moment_songs m where m.couple_id = v_couple and m.user_id = p_bot) then
    v_actions := array_append(v_actions, 'set_moment_song');
  end if;
  if exists (select 1 from public.songs s where s.couple_id = v_couple and s.shared_by = p_caller
             and not exists (select 1 from public.song_reactions r where r.song_id = s.id and r.user_id = p_bot)) then
    v_actions := array_append(v_actions, 'react_song');
  end if;
  return v_actions;
end
$$;

revoke execute on function private.dev_run_action(uuid, uuid, text, jsonb), private.dev_pending_actions(uuid, uuid)
  from public, anon, authenticated;
