# M21E: Guess the song

**Goal:** pick a few seconds of a real song and let your partner guess it. And a quick round about your own list: who sent it?

**Depends on:** M21B (Spotify as the player) and M21D (rounds, guess, reveal, judging). **Branch:** `m21e-guess-the-song`. PR title `M21E: Guess the song`.

**Read first:** `docs/design/14-music.md` §5.6, §5.8, §6.2, §6.3, mockups `docs/mockups/music/index.html`, group M21E, `13-explore-games.md` §2 and §14, D-S08.

## Scope

**In:** clips of 5, 10 or 20 seconds of a song, played by each person's Spotify, the picker with a start point, a listen before sending, hint, "5 more seconds", the full-screen round, the offer of Hum it without Spotify Premium, reveal and judging as in Hum it, "Who sent it?" with five songs from Our songs, with sound or with covers only, feed, push, streak.

**Out:** live play against the clock, points and tables, songs that Flove chooses from a service.

## First step

Play one clip on the dev build before building screens, on both phones, and write the result into `decisions.md`: how exact `play`, `seekTo` and `pause` are, whether the first second of the song is heard before the jump, and what of Spotify's notification can be seen while Flove is full screen.

## Backend

1. Migration: the M21E columns of `guess_rounds`, `kind = 'clip'`, `play_clip(id)`, `more_seconds(id)` (twice at most), `who_rounds` and `who_answers`.
2. **The secret:** before the guess the guesser reads neither title, artist and hint nor `spotify_id` from any table or list. `play_clip` gives the id for playing and nothing else.
3. `start_who_round()` draws five different songs of the couple at random (at least 12 needed, hums and sealed letters left out) and sends the partner a push; `answer_who_round(id, answers)` once per person; answers of the partner only after my own.
4. `save_round` for a clip puts the real song in Our songs, or does nothing when it is there already.
5. pgTAP `153_clips.test.sql`: the secret in every state, `more_seconds`, both answers of "Who sent it?", fewer than 12 songs, a sealed letter's song never drawn.

## Android

1. Tiles "Guess the song" and "Who sent it?" (`BeyondTile`) under Beyond games.
2. `ClipPlayer` on top of M21B's `PlaybackController`: start, stop at the player's own position, 5 more seconds, pause after the clip. If the start of the song can be heard before the jump, set the phone's media volume to 0 for that moment and back.
3. Start point: a bar with the song's length and a handle, "Play from here", length chips. Without a known length, minutes and seconds.
4. Full screen from the tap on Play until the guess is sent (§6.2), screen kept on; Back leaves the round and pauses Spotify. The mini player, Flove's own notifications and the last-played song in Our songs show no title while a round is open.
5. "No peeking at Spotify" under the clip. When one side can't start songs (`music_people`), the page offers Hum it with title and artist filled in.
6. "Who sent it?" as in the mockup: cover and title, play when Spotify can, two avatars, three months, next; the result with the lines written back then.
7. The next free Room version.

## Strings

EN and DE for all steps, feed and push. Words of `13-explore-games.md` §14.

## Tests

- Unit: clip timing with fake players (late start, buffering, a pause in between), both sides with and without Spotify Premium, no title in any state before the guess, the draw of five.
- Screenshots, modern-en and small-de: pick the clip, listen and guess, without Spotify Premium, reveal, "Who sent it?" question with sound and with covers, result.

## Acceptance criteria

- The partner hears the chosen seconds and no more, and Flove shows the title only after the guess.
- During a round nothing on Flove's screen names the song, and the status bar stays hidden.
- Without Spotify Premium on one side nobody gets stuck: Hum it is one tap away, and "Who sent it?" works with covers.
- "Who sent it?" gives both the same five songs, and neither sees the other's answers first.

## Phone test script

1. Explore → Guess the song → pick one from Our songs → 10 seconds from the chorus → listen → send.
2. Partner: push → Play → the clip stops by itself → "5 more seconds" → guess.
3. The same with Spotify disconnected on one phone.
4. Try to see the title without cheating on purpose, on both phones, and say in the PR whether the round is still fun.
5. "Who sent it?": both play, then compare.

## Setup by Burak

Nothing new. Both phones need what M21B needs.

## Test partner bot (from M04A)

"Send a song clip", "Guess my clip", "Play Who sent it?". pgTAP cases.
