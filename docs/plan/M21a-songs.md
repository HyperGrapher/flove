# M21A: Songs on Home, and Our songs

**Goal:** a song you hear in Spotify or YouTube Music is with your partner two taps later, with its name and cover, as today's song on Home, and stays in "Our songs". And what is playing in Spotify right now is one tap away from being your song of the moment.

**Depends on:** M20 (merged 2026-12-24). **Branch:** `m21a-songs`. PR title `M21A: Songs`.

**Read first:** `docs/design/14-music.md` "The idea", §1 to §5.3, §5.7 and §9 (all rules are there; this file is the work list), mockups `docs/mockups/music/index.html`, group M21A, `02-backend.md` §4.13, `05-feed.md` (music rows), decisions D-S01 to D-S04, D-S12, D-S13.

**Needs no setup.** Names and covers come from the services' open oEmbed addresses. When `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` or `YOUTUBE_API_KEY` exist, the same lookup also gives artist and length. Don't wait for Burak's setup.

## Scope

**In:** the share target and paste field, `songs` / `song_reactions` / `music_tracks`, the Edge Function `music` (`resolve`, `config`), Today's song on Home, three reactions, Song of the moment below it with "Add current Spotify song" (Spotify's broadcast), Our songs as list and covers, the song's page, naming and removing a song, opening it in its app, feed rows, push, export and deletion, Test partner action, the Flove covers.

**Out:** search and songs on memories or letters (M21C), playing and steering Spotify (M21B), the games (M21D, M21E), albums and playlists, other services. Leave no placeholder for them.

## Backend

1. One migration after the newest one (`20261231270000_…` on 2026-12-24, so for example `20261231280000_songs.sql`): the tables `songs`, `song_reactions`, `music_tracks` and `moment_songs` of `14-music.md` §4.1 without the columns of later milestones, RLS, indexes (`songs (couple_id, created_at desc)`, the unique day index).
2. `private.music_on(name)` (§3), readable by the service role only.
3. Functions of §4.3, all with `revoke` and `grant`. `share_song` compares the id with a pattern per service and never takes a cover or a web address from the phone.
4. Feed types `song_shared`, `song_reacted`, `songs_changed` (§4.5), `private.push_types` with open targets `song` and `songs`, one push per person and couple day.
5. Edge Function `music` with `verify_jwt = false` in `config.toml` and its own token check, `resolve` exactly as §4.4, `config` as §3, `cleanTitle` with a table of examples.
6. `supabase.yml`: pass `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` and `YOUTUBE_API_KEY` to the step "Set Edge Function secrets", each only when it exists.
7. Export: my songs with title, artist, line, link and day, my reactions, and my song of the moment. `earlier_couples` too. Account deletion and unpairing follow the other couple tables.
8. A small second migration for the Test partner: `share_song` (a real, well-known public track per service, so the lookup is tried too) `set_moment_song` and `react_song`.
9. pgTAP `150_songs.test.sql`: RLS (member, non-member, former partner), `music_tracks` readable only for a visible song and never writable, one pick per day and what a second pick does, title needed without a track, bad ids, the daily limit, reactions only on the partner's song, delete and its links, no title in any payload or outbox row, one push a day, one moment per person that replaces the last and leaves no history, a moment kept once and only once, no push and no feed row for a moment, `music_on` with and without an off row. Deno tests for `resolve` (§4.4: every host, `/intl-de/`, tracking parameters gone, `spotify.link` to another host refused, albums refused, without a key, with a key, key refused and oEmbed used, slow service) and `config` (with and without keys and off rows) with a fake `fetch`.

## Android

1. `core:model`: `Song`, `Track`, `SongService`, `SongReaction`, `SongLink` (reads the id; shares its example links with the Deno test in one JSON file), keys `SongsKey`, `SongKey(id)`, `ShareSongKey(text)`.
2. Room 15 to 16 (`songs`, `song_reactions`, `music_tracks`, `moment_songs`). `SongsRepository`, `SongsDataSource`, fakes, sync on the three feed types.
3. `ShareSongActivity` (§5.1): `ACTION_SEND` `text/plain`, label "Flove", forwards into Flove's own task. Works from a cold start, signed out and unpaired. `<queries>` for `com.spotify.music` and `com.google.android.apps.youtube.music`.
4. `CurrentSong` in `core:data`: an interface, and `SpotifyBroadcast` as its first source (§5.7), registered in code only while Home or the picker is visible, `RECEIVER_EXPORTED` from Android 13 on. **Try it on the dev build before building the card:** does registering give the last song at once, on Android 8 and on a current Android? Write the answer into `decisions.md`.
5. New module `feature:music`: the share sheet with its four states, Our songs (list and covers), the song's page. Home cards "Today's song" and, right below, "Song of the moment" (§5.2.1, six states) in `feature:home`, wide card in `feature:us` above the six tiles (`#us`).
6. `core:designsystem`: `SongCover(track, seed)` (the track's cover, the drawn one while it loads or without one; eight drawings), `SongRow`, `Turntable`, all in the gallery. Coil caches covers on disk. Reuse `ReactionBar` if it fits.
7. The glow of the song's page from the cover's colours (§5.3), computed off the main thread and kept.
8. Feed rows with title and cover from Room, notification texts, switch "Songs" in Settings → Notifications, deep links `flove://open/song/{id}` and `flove://open/songs`.

## Strings

All texts of the M21A mockups, EN and DE, plurals for songs and reactions. "Open Spotify" / "Spotify öffnen".

## Tests

- Unit: `SongLink` with the shared examples, the sheet's default choice, title and cover order (§4.2), Home states, countdown to the couple's day start in another time zone, the current song (playing, paused, last played, podcast, advert, wrong id, old broadcast), Undo, a change that arrives while Home is open, share while signed out.
- Screenshots, modern-en and small-de: Home card (both, partner only, nobody), Song of the moment (both, just added, empty, just changed, nothing playing, Spotify not telling), share sheet (found, typed, pick, wrong link), Our songs (list, covers, empty), song page (with a cover, with a Flove cover), Us, feed rows. Compare each with its mockup. Tests use a test picture as the cover, never a real one.

## Acceptance criteria

- Sharing from Spotify and from YouTube Music opens the sheet in Flove, on Android 8 and on a current Android, with name and cover, and Back returns to the music app.
- The partner gets one push, sees the song on Home and can react; both see it in Our songs.
- With "Device Broadcast Status" on, one tap on "Add current Spotify song" puts the playing song on the partner's Home, and an open Home there changes by itself.
- With no key set, name and cover still fill in, and no error appears.
- A removed song is gone from both phones and from the feed.
- No title in feed payloads, pushes or logs.

## Phone test script

1. S7: open a song in Spotify → Share → Flove. The sheet opens with name and cover. Send it as today's song with a line.
2. Partner's phone: the push "… picked today's song" opens the song. React with "On fire". The arrow opens the app.
3. Partner's phone: share a song from YouTube Music. Home shows both, one under the other.
4. Share a second song on the same day: "Only to Our songs" is chosen. Then make it today's song: the first one is still in Our songs.
5. Both phones, in Spotify: Settings → Playback → Device Broadcast Status on. Play a song, open Flove: Home names it under "Add current Spotify song". Tap: the other phone shows it, with Home open and after opening it. Play another one and tap again. Keep one with the heart: it is in Our songs.
6. Pause Spotify, play a podcast, turn the setting off: what does the button say each time?
7. Us → Our songs: months, chips, and the switch to covers. Remove one of your songs: it disappears on both phones.
8. Share an album, and a news page from the browser: Flove says kindly that it can't read that.
9. S7: airplane mode, share a song: the sheet works, Send says that there is no connection, and your words stay.

## Setup by Burak

Nothing in the services. For "Add current Spotify song" each of you turns on one setting in the Spotify app (step 5 above); from M21B on it isn't needed any more. If the Spotify keys are already there as repository secrets, the artist fills in too (section I1 of `docs/setup/before-you-start.md`).

## Test partner bot (from M04A)

"Share a song", "Change the song of the moment" and "React to my song" on the Test partner screen, both in "Do everything pending", with pgTAP cases.

## Notes

- The live answers of Spotify and YouTube could not be tried when this was planned. Once the function is on `flove-dev`, call `resolve` for one link of each service first, and note differences in `decisions.md`.
- If the broadcast turns out not to work on one of the two phones, keep Song of the moment with the picker and leave the button to M21B on that phone; say so in the PR.
- If the PR grows past about 3,000 changed lines, move the covers view and the page's glow to a follow-up, not the share target.
