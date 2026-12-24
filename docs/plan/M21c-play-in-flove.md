# M21C: Play in Flove

**Goal:** hear any song without leaving Flove: whole songs through the Spotify app or YouTube's player, a clip in Spotify's own player for whoever has no Spotify Premium.

**Depends on:** M21A (uses matches and moments when M21B is merged). **Branch:** `m21c-play`. PR title `M21C: Play in Flove`.

**Read first:** `docs/design/14-music.md` §3, §5.6, §9, mockups `music/connect.html`, `music/play.html`, `01-architecture.md` §9, D-S05, D-S06.

## Scope

**In:** Settings → Music, "Connect Spotify" with every state, playing through Spotify's App Remote kit, both embedded players, the choice between the three ways, the mini player, Play all, memories and letters with sound.

**Out:** the Spotify account on the server (M21F), listening together (M21G), sound with the screen off from an embedded player.

## The Spotify kit

1. App Remote is not on Maven Central. It comes as `spotify-app-remote-release-<version>.aar` with Spotify's releases on GitHub (`spotify/android-sdk`; 0.8.0 was the newest found while planning). **First step of this milestone:** look at the newest release and note version and licence in `decisions.md`.
2. The build downloads it from that release with a fixed version and a SHA-256 check, so the file is not in the repo. If the sandbox cannot reach the host, tell Burak which one (`CLAUDE.md`, start of a session) and go on with step 4.
3. New module `core:spotify` with the only code that touches the kit. `core:data` has the interface `SongPlayer` with three implementations: `SpotifyAppPlayer`, `SpotifyEmbedPlayer`, `YouTubePlayer`, and `SongPlayers` that picks one (§5.6).
4. It needs `gson`. Keep rules for R8 go into the module; master builds are shrunk (D-342), so test the `v0.1.n` build once after the merge.

## Backend

None. `config` already answers `spotify_play`.

## Android

1. `FLOVE_SPOTIFY_CLIENT_ID` in `android.yml` from the secret `SPOTIFY_CLIENT_ID`, into `BuildConfig`. The client **secret** never gets near the app. Without the id the Spotify app's way is left out and the embedded player is used.
2. Connect flow, capability check, lifecycle and errors as §5.6. Redirect address `flove-spotify://callback`, for Flove B `flove-b-spotify://callback`, as a manifest placeholder per variant.
3. Embedded players in one hardened web view class: no file access, navigation only inside the player, one bridge that passes state, position and errors out. Created on "Play", destroyed when playback is closed.
4. `PlaybackController` (one per app): current song, state, position, what comes next. The song's page, the mini player, Play all and moments all use it.
5. Mini player above the tab bar; check that it covers no button on any page, with the keyboard open and at 360 dp.
6. Moments with sound (§5.6), audio focus, silent mode, TalkBack.
7. No Room change expected.

## Strings

EN and DE for every state and every error of §5.6. Always "Spotify Premium", never "Premium" alone.

## Tests

- Unit with fake players: which way is picked (with and without the app, Spotify Premium, a match, `embeddable`), every state of the switch, no approval page without a tap, disconnect on leaving, Play all skips what can't play, the next five in Spotify's queue, moments off by default and stopped on leaving, errors.
- Screenshots, modern-en and small-de: Settings → Music (off, with Spotify Premium, without, not installed), song page playing in each of the three ways, mini player over Home, memory with sound. Embedded players don't render in tests: use a placeholder.

## Acceptance criteria

- One tap on "Play" gives sound for every Spotify and YouTube song, whatever the person has installed or pays for.
- With Spotify Premium the whole song plays through the Spotify app and goes on when Flove closes.
- The mini player follows through all tabs, and Play all goes from a Spotify song to a YouTube song by itself.
- On the S7 the players start and pages scroll without stutter.

## Phone test script

1. Settings → Music → Connect Spotify → say yes in Spotify. The line says what works.
2. A Spotify song → Play → pause, seek → go to Home: the mini player is there → close Flove: Spotify plays on.
3. Partner's phone: the same with the partner's Spotify account.
4. A YouTube Music song → Play → the video plays → Home: it goes on in the mini player.
5. Turn the switch off and play the Spotify song again: Spotify's own player appears in the page. Write in the PR whether you heard a clip or the whole song.
6. Our songs → Play all, with songs of both services.
7. Turn on "Play songs with memories and letters", open a memory with a song, leave it.
8. S7: all of it once, and look for heat and stutter.
9. After the merge: once more with `v0.1.n`.

## Setup by Burak

Section I1 of `docs/setup/before-you-start.md`, the part "for M21C": both app packages with the SHA-1, the redirect addresses, and both Spotify accounts under User Management.

## Test partner bot (from M04A)

Nothing to add: playing is between a person and their own music app.

## Notes

- If the PR grows past about 3,000 changed lines, move Play all and moments with sound to a follow-up.
