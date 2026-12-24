# M21A: Share a song, Today's song, Our songs

**Goal:** a song you hear in Spotify or YouTube Music is with your partner two taps later, as today's song on Home, and stays in "Our songs".

**Depends on:** M20 (merged 2026-12-24). **Branch:** `m21a-songs`. PR title `M21A: Songs`.

**Read first:** `docs/design/14-music.md` §1 to §5.3 and §7 to §9 (all rules are there; this file is the work list), mockups `music/home.html`, `share.html`, `our-songs.html`, `song.html`, `02-backend.md` §4.13, `05-feed.md` (music rows), decisions D-S01 to D-S06.

**Works without any key.** With no `YOUTUBE_API_KEY` and no Spotify keys, every song asks for its name and everything else is complete. Don't wait for Burak's setup.

## Scope

**In:** the share target and paste field, `songs` / `song_reactions` / `song_meta`, `music_config()` and its switches, the Edge Function `music` (`resolve`, `refresh`), Today's song on Home, three reactions, Our songs, the song's page, naming and removing a song, opening it in its app, feed rows, push, export and deletion, Test partner action, the Flove covers.

**Out:** search and songs on memories or letters (M21B), sound inside Flove (M21C), Hum it (M21D), albums and playlists, other services. Leave no placeholder for them.

## Backend

1. One migration after the newest one (`20261231270000_…` on 2026-12-24, so for example `20261231280000_songs.sql`): the three tables of `14-music.md` §4.1 without the columns of later milestones, RLS, indexes (`songs (couple_id, created_at desc)`, the unique day index).
2. `private.music_on(name)` and `music_config()` (§3.1). `spotify_*` and `youtube_search` default to on only where `private.settings` has `environment = 'dev'`.
3. Functions of §4.3, all with `revoke` and `grant`. `share_song` compares the id with a pattern per service and never takes artwork or a web address from the phone.
4. Feed types `song_shared`, `song_reacted`, `songs_changed` (§4.5), `private.push_types` with open targets `song` and `songs`, one push per person and couple day.
5. Edge Function `music` with `verify_jwt = false` in `config.toml` and its own token check, `resolve` exactly as §4.4, `refresh` with the shared hook secret. Job `song-meta-refresh`, daily 03:30 UTC, through `net.http_post` like `purge-files`: refresh what expires within 2 days and is still used, delete the rest.
6. `supabase.yml`: pass `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` and `YOUTUBE_API_KEY` to the step "Set Edge Function secrets", each only when it exists.
7. Export: my songs with own words, line, link and day, and my reactions; never service data. `earlier_couples` too. Account deletion and unpairing follow the other couple tables.
8. A small second migration for the Test partner: `share_song` (a canned song of the bot, own words) and `react_song`.
9. pgTAP `150_songs.test.sql`: RLS (member, non-member, former partner), `song_meta` readable only for a visible song and never writable, one pick per day and what a second pick does, title needed without service data, bad ids, the daily limit, reactions only on the partner's song, delete and its links, no title in any payload or outbox row, one push a day, `music_config()` with and without the dev row. Deno tests for `resolve` (§4.4: every host, `/intl-de/`, tracking parameters gone, `spotify.link` to another host refused, albums refused, no key, slow service) and `refresh`, with a fake `fetch`.

## Android

1. `core:model`: `Song`, `SongService`, `SongReaction`, `SongLink` (reads the id; shares its example links with the Deno test in one JSON file), keys `SongsKey`, `SongKey(id)`, `ShareSongKey(text)`.
2. Room 15 to 16 (`songs`, `song_reactions`; service data as columns with `expires_at`, dropped when it passes). `SongsRepository`, `SongsDataSource`, fakes, sync on the three feed types.
3. `ShareSongActivity` (§5.1): `ACTION_SEND` `text/plain`, label "Flove", forwards into Flove's own task. Works from a cold start, signed out and unpaired. `<queries>` for `com.spotify.music` and `com.google.android.apps.youtube.music`.
4. New module `feature:music`: the share sheet with its four states, Our songs, the song's page. Home card in `feature:home`, tile in `feature:us` (the tiles become seven: check the row layout at 360 dp).
5. `core:designsystem`: `SongCover(seed)` with eight drawings, `SongRow`, `Turntable`, all in the gallery. Reuse `ReactionBar` if it fits.
6. Service artwork on the song's page only, as §5.3 says, and only when the official logo files are in the repo.
7. Feed rows, notification texts, switch "Songs" in Settings → Notifications, deep links `flove://open/song/{id}` and `flove://open/songs`.

## Strings

All texts of the four mockups, EN and DE, plurals for songs and reactions. "Open Spotify" / "Spotify öffnen".

## Tests

- Unit: `SongLink` with the shared examples, the sheet's default choice, title fallback order (§4.2), service data gone after `expires_at`, Home states, countdown to the couple's day start in another time zone, share while signed out.
- Screenshots, modern-en and small-de: Home card (both, partner only, nobody), share sheet (found, typed, pick, wrong link), Our songs (filled, empty), song page (Flove cover; service artwork with a test picture). Compare each with its mockup.

## Acceptance criteria

- Sharing from Spotify and from YouTube Music opens the sheet in Flove, on Android 8 and on a current Android, and Back returns to the music app.
- The partner gets one push, sees the song on Home and can react; both see it in Our songs.
- With all keys missing, nothing looks broken and no error appears.
- A removed song is gone from both phones and from the feed.
- No service title or artwork address in `songs`, the feed, pushes, the export or logs.

## Phone test script

1. S7: open a song in Spotify → Share → Flove. The sheet opens. Look whether the name is already there, and write in the PR what you saw. Send it as today's song with a line.
2. Partner's phone: the push "… picked today's song" opens the song. React with "On fire". The arrow opens the app.
3. Partner's phone: share a song from YouTube Music. Home shows both, one under the other.
4. Share a second song on the same day: "Only to Our songs" is chosen. Then make it today's song: the first one is still in Our songs.
5. Us → Our songs: both months and chips work. Remove one of your songs: it disappears on both phones.
6. Share an album, and a news page from the browser: Flove says kindly that it can't read that.
7. S7: airplane mode, share a song: the sheet works, Send says that there is no connection, and your words stay.

## Setup by Burak

Nothing is required. To have names filled in: section I1 (Spotify keys as repository secrets) and I2 (YouTube key) of `docs/setup/before-you-start.md`. After adding a secret, run the workflow "Supabase" again.

## Test partner bot (from M04A)

"Share a song" and "React to my song" on the Test partner screen, both in "Do everything pending", with pgTAP cases.

## Notes

- The live answers of Spotify and YouTube could not be tried when this was planned. If a field is named differently, follow the service's current reference and note it in `decisions.md`.
- If the PR grows past about 3,000 changed lines, move reactions and the Home card's countdown to a follow-up, not the share target.
