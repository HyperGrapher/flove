# M21B: Spotify as the player

**Goal:** Flove is the remote for the Spotify app: connect once, then every song in Flove plays with one tap, and Flove knows what is playing. The sound always comes from Spotify.

**Depends on:** M21A. **Branch:** `m21b-spotify`. PR title `M21B: Spotify as the player`.

**Read first:** `docs/design/14-music.md` "The idea", §3, §5.6 to §5.8, §9, mockups `docs/mockups/music/index.html`, group M21B, `01-architecture.md` §9, D-S05, D-S06, D-S12, D-S13.

## Scope

**In:** Settings → Music, "Connect Spotify" with every state, the current song through the kit (better than M21A's broadcast), play, pause, seek, next and queue, the mini player, Play all, what a phone without Spotify Premium or without Spotify does.

**Out:** any player inside Flove, sound with memories and letters (M21C), the Spotify account on the server (M21F), listening together (M21G).

## The Spotify kit

1. App Remote is not on Maven Central. It comes as `spotify-app-remote-release-<version>.aar` with Spotify's releases on GitHub (`spotify/android-sdk`; 0.8.0 was the newest found while planning). **First step of this milestone:** look at the newest release and note version and licence in `decisions.md`.
2. The build downloads it from that release with a fixed version and a SHA-256 check, so the file is not in the repo. If the sandbox cannot reach the host, tell Burak which one (`CLAUDE.md`, start of a session) and go on with step 4.
3. New module `core:spotify` with the only code that touches the kit. `core:data` has the interfaces `SpotifyRemote` (connect, state, play, pause, seek, next, queue, what this account can do) and `CurrentSong` (from M21A) with a fake for tests.
4. It needs `gson`. Keep rules for R8 go into the module; master builds are shrunk (D-342), so test the `v0.1.n` build once after the merge.

## Backend

1. Migration: `music_people`, `set_music_ability(p_can_play)`, readable by the couple, cleared on unpairing and account deletion.
2. `config` already answers `spotify_play`. pgTAP `156_music_people.test.sql`.

## Android

1. `FLOVE_SPOTIFY_CLIENT_ID` in `android.yml` from the secret `SPOTIFY_CLIENT_ID`, into `BuildConfig`. The client **secret** never gets near the app. Without the id, Play opens Spotify at the song and the broadcast of M21A stays in charge.
2. Connect flow, capability check, lifecycle and errors as §5.6. Redirect address `flove-spotify://callback`, for Flove B `flove-b-spotify://callback`, as a manifest placeholder per variant.
3. `CurrentSong` from the kit when connected, else the broadcast (§5.7). The sheet "Flove can't see Spotify yet" now offers "Connect Spotify" first.
4. `PlaybackController` (one per app): current song, state, position, what Flove started, what comes next. The song's page, Home, the mini player and Play all use it, later moments, the games and Listen together.
5. Play and pause buttons on Today's song, Song of the moment, Our songs and the song's page. A YouTube Music song opens YouTube Music until M21C finds its Spotify version.
6. Mini player above the tab bar; check that it covers no button on any page, with the keyboard open and at 360 dp.
7. Without Spotify Premium and without Spotify: exactly the table of §5.8, no disabled button.
8. No Room change expected.

## Strings

EN and DE for every state and every error of §5.6. Always "Spotify Premium", never "Premium" alone.

## Tests

- Unit with a fake remote: every state of the switch, no approval page without a tap, disconnect on leaving, current song from the kit and from the broadcast, Play with each of the three kinds of phone, Play all skips what Spotify doesn't have, five in the queue, a song changed in Spotify itself, errors.
- Screenshots, modern-en and small-de: Settings → Music (off, with Spotify Premium, without, not installed), song page playing, song page without Spotify Premium, mini player over Home, Play all.

## Acceptance criteria

- After one yes in Spotify, "Add current Spotify song" works on every phone, with no setting in Spotify.
- With Spotify Premium one tap on Play starts the song in Spotify, and it goes on when Flove closes.
- Pausing in Spotify's notification shows in Flove at once, and the other way round.
- Flove makes no sound of its own anywhere.

## Phone test script

1. Settings → Music → Connect Spotify → say yes in Spotify. The line says what works.
2. Turn "Device Broadcast Status" off in Spotify, play something, open Flove: "Add current Spotify song" shows it. Tap.
3. A Spotify song → Play → pause, seek → go to Home: the mini player is there → close Flove: Spotify plays on.
4. Partner's phone: the same with the partner's Spotify account.
5. Our songs → Play all → close Flove: the next song still comes.
6. If one of you has no Spotify Premium: what does Play do there? Write it in the PR.
7. S7: all of it once.
8. After the merge: once more with `v0.1.n`.

## Setup by Burak

Section I1 of `docs/setup/before-you-start.md`, the part "for M21B": the client id as repository secret, both app packages with the SHA-1, the redirect addresses, and both Spotify accounts under User Management.

## Test partner bot (from M04A)

"Can play in Spotify" yes or no, so both sides of §5.8 can be seen alone.

## Notes

- If the PR grows past about 3,000 changed lines, move Play all to a follow-up.
