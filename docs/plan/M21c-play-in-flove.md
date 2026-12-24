# M21C: Play in Flove

**Goal:** hear a song without leaving Flove: through the Spotify app for whoever has Spotify Premium (test builds), and in YouTube's own player for everybody.

**Depends on:** M21A. **Branch:** `m21c-play`. PR title `M21C: Play in Flove`.

**Read first:** `docs/design/14-music.md` §3, §5.6, §9, mockups `music/connect.html`, `music/play.html`, `01-architecture.md` §9, D-S03, D-S06.

## Scope

**In:** Settings → Music, "Connect Spotify" with every state, play and pause through Spotify's App Remote kit, the YouTube IFrame player on the song's page.

**Out:** queue, playlists, listening together, mini player on other pages, background sound from Flove, Spotify's Web API for playback, any server change for the Spotify account.

## The Spotify kit

1. App Remote is not on Maven Central. It comes as `spotify-app-remote-release-<version>.aar` with Spotify's releases on GitHub (`spotify/android-sdk`; 0.8.0 was the newest found while planning). **First step of this milestone:** read the licence in that repository and the files of the newest release, and note both in `decisions.md`.
2. **Don't commit the file to this public repo** unless its licence clearly allows it. Let the build download it from that release with a fixed version and a SHA-256 check, only when `FLOVE_DEV_TOOLS=true`. If the sandbox cannot reach the host, tell Burak which one (`CLAUDE.md`, start of a session) and go on with step 4.
3. New module `core:spotify` with the only code that touches the kit, linked by `:app` under the same condition as `feature:devtools`. `core:data` has the interface `SpotifyPlayer`; without the module a "not available" implementation is used and the Spotify group is missing in Settings → Music.
4. It needs `gson`. Keep rules for R8 go into the module; master builds are shrunk (D-342), so test the `v0.1.n` build once after the merge.

## Backend

None for Spotify. `music_config()` already has `spotify_play` and `youtube_player`; set the defaults of §3.1 if M21A has not.

## Android

1. `FLOVE_SPOTIFY_CLIENT_ID` in `android.yml` from the secret `SPOTIFY_CLIENT_ID`, into `BuildConfig`. The client **secret** never gets near the app. Without the id: "not configured", the Spotify group is hidden.
2. Connect flow, capability check, lifecycle and errors as §5.6. Redirect address `flove://spotify`: check that it does not collide with `flove://open`, `flove://invite` and `flove://auth`. Flove and Flove B share the scheme, so the chooser may appear; if it does, give Flove B its own address.
3. Song page: "Play here" (Spotify with on-demand play, or YouTube with `embeddable` not false), pause, progress, "Playing in Spotify". Controls below the artwork, never on it.
4. YouTube: a WebView with the IFrame player as §5.6. Created on "Play here", destroyed when the page goes. Hardened: no file access, no bridge, navigation only inside the player.
5. Settings → Music with YouTube's terms and Google's privacy policy as links.
6. No Room change expected.

## Strings

EN and DE for every state and every error of §5.6. Always "Spotify Premium", never "Premium" alone.

## Tests

- Unit with a fake `SpotifyPlayer`: every state of the switch, capability yes and no, disconnect on leaving, no approval page without a tap, YouTube paused on `onStop`, errors.
- A Gradle check like `partnerBVariantCheck`: a build without `FLOVE_DEV_TOOLS` contains no class of `com.spotify`.
- Screenshots, modern-en and small-de: Settings → Music (off, with Spotify Premium, without, not installed, without the kit), song page playing (Spotify), before play (YouTube). The player itself does not render in tests: use a placeholder.

## Acceptance criteria

- With Spotify Premium, one tap plays the chosen song; without it, the same place opens Spotify, and nothing promises more.
- YouTube loads nothing before the tap, fills the width, has nothing on top and stops when the page or the app is left.
- On the S7 the player starts and the page scrolls without stutter.
- A build without dev tools has no trace of the Spotify kit.

## Phone test script

1. Settings → Music → Connect Spotify → say yes in Spotify. The line says whether songs play or open.
2. A Spotify song → Play here → sound from Spotify → pause in Flove → leave the page: Spotify goes on as you left it.
3. Partner's phone: the same with the partner's Spotify account.
4. A YouTube Music song → Play here → the video plays → go Home: it stops.
5. Turn the switch off: the song opens Spotify again.
6. S7: both once, and look for heat and stutter.
7. After the merge: once more with `v0.1.n`.

## Setup by Burak

Section I1 of `docs/setup/before-you-start.md`, the part "for M21C": both app packages with the SHA-1, the redirect address, and both Spotify accounts under User Management.

## Test partner bot (from M04A)

Nothing to add: playing is between a person and their own music app.
