# M21F: Listening now, recently played, a shared playlist

**Goal:** Flove knows what you play in Spotify, as far as you let it: your partner sees what you are listening to, today's song is one tap from your last plays, and Our songs exists as a playlist in Spotify.

**Depends on:** M21C (picker, matches). **Branch:** `m21f-spotify-account`. PR title `M21F: Spotify account`.

**Read first:** `docs/design/14-music.md` §7 and §9, mockups `docs/mockups/music/index.html`, group M21F, `02-backend.md` (Vault, hook secrets), D-S09.

## Scope

**In:** connecting the account (PKCE), scopes one by one, Listening now inside the Song of the moment card, the current song from another device, recently played in the picker, "Songs you both play", the Our songs playlist, disconnecting, "Connect again" before the 180 days end.

**Out:** pushes about listening, any history of listening, controlling Spotify through the Web API, YouTube accounts, notification access for other music apps.

## Backend

1. Migration: `private.music_accounts`, the refresh token as a Vault secret, `set_music_sharing(p_now, p_taste)`, unpairing and account deletion clear it.
2. `music` actions: `connect` (code and verifier), `disconnect`, `now` (partner's or mine), `recent`, `common`, `playlist_create`, `playlist_sync`. Access tokens only in memory. A refresh answer with a new refresh token replaces the old one, in one transaction. `invalid_grant` marks the account as "connect again" and never retries.
3. `now`: only when the partner's `show_now` is on and the couple is active; one answer shared for 20 seconds; answers track, position, playing and the server's time.
4. `recent` answers only its owner. `common` needs `share_taste` of both, is kept for a day, and holds only what is on both lists plus up to three "you don't know it yet".
5. `playlist_sync` after `song_shared`, `songs_changed` and a new match, at most every 10 minutes per person, in steps of 100. A playlist deleted in Spotify turns the switch off.
6. pgTAP `154_music_accounts.test.sql` (nobody reads the table, sharing off by default, unpairing, deletion, export without a token) and Deno tests for every action with a fake `fetch` (expired token, rotated token, `invalid_grant`, 429 with `Retry-After`, nothing playing, private episode or advert).

## Android

1. Sign-in in a browser tab with `flove-spotify://account` (Flove B `flove-b-spotify://account`), state and verifier kept through process death.
2. Settings → Music, group "Your Spotify": three switches, each with one line that says what the partner sees, and Disconnect.
3. Listening now as the live line of the Song of the moment card (§7: one card, never two; one row when both are the same song), every 30 seconds while Home is visible, none in the background; the bar moves by itself between answers. A device other than this phone feeds "Add current Spotify song" through `now` as well. The heart is the existing "Thinking of you" with its own text.
4. "Recently played" as the picker's first tab. "Songs you both play" as a card on top of Our songs.
5. While my switch is on: a small line on my own Home, "Deniz can see what you're listening to", tap for the switch.

## Strings

EN and DE for the page, every switch, the card, "Connect Spotify again" and errors.

## Tests

- Unit: the sign-in's state and errors, card states (playing, paused, nothing, old answer), polling stops when Home is left, counting equal plays.
- Screenshots, modern-en and small-de: the account page (off, on, connect again), Home with a live line above the chosen song and with both the same, recently played, "Songs you both play".

## Acceptance criteria

- With the switch on, the partner's Home shows the song within 30 seconds; with it off, never.
- No list of what somebody listened to is stored anywhere.
- The playlist in Spotify has every Spotify song and every certain match, and follows new and removed songs.

## Phone test script

1. Settings → Music → Your Spotify → "Show Deniz what I'm listening to" → say yes in the browser.
2. Play something in Spotify. Partner's phone: Home shows it on the Song of the moment card. "Listen too" and the heart. Play on a computer: "Add current Spotify song" finds it.
3. Turn it off: the live line is gone, the chosen song stays, on the partner's phone within a minute.
4. Pick today's song from "Recently played".
5. "Put Our songs in Spotify", look into Spotify, then share one more song and remove one.
6. Partner connects too: "Songs you both play" appears.

## Setup by Burak

Section I1 of `docs/setup/before-you-start.md`: the two redirect addresses ending in `account`. Everything else is there from M21C and M21B.

## Test partner bot (from M04A)

"Play a song in Spotify" (a canned answer for `now`, in the dev project only) and "Share your top songs". pgTAP cases.
