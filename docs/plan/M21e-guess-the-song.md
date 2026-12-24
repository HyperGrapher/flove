# M21E: Guess the song

**Goal:** pick a few seconds of a real song and let your partner guess it. And a quick round about your own list: who sent it?

**Depends on:** M21C (players) and M21D (rounds, guess, reveal, judging). **Branch:** `m21e-guess-the-song`. PR title `M21E: Guess the song`.

**Read first:** `docs/design/14-music.md` §5.6, §6.2, §6.3, mockup `music/guess.html`, `13-explore-games.md` §2 and §14, D-S08.

## Scope

**In:** clips of 5, 10 or 20 seconds from Spotify and YouTube songs, the picker with a start point, a listen before sending, hint, "Give me 5 more seconds", the hidden title, reveal and judging as in Hum it, "Who sent it?" with five songs from Our songs, feed, push, streak.

**Out:** live play against the clock, points and tables, songs that Flove chooses from a service.

## First step

Try the three ways to play a clip on the dev build before building screens, and write the result into `decisions.md`: how exact `seekTo` and `pause` are in the Spotify app, where YouTube really starts, and whether Spotify's embedded player takes a start time when it plays only a clip.

## Backend

1. Migration: the M21E columns of `guess_rounds`, `kind = 'clip'`, `play_clip(id)`, `more_seconds(id)` (twice at most), `who_rounds` and `who_answers`.
2. **The secret:** before the guess the guesser reads neither title, artist and hint nor `service` and `external_id` from any table or list. `play_clip` gives the id for playing and nothing else.
3. `start_who_round()` draws five different songs of the couple at random (at least 12 needed, hums and sealed letters left out) and sends the partner a push; `answer_who_round(id, answers)` once per person; answers of the partner only after my own.
4. `save_round` for a clip puts the real song in Our songs, or does nothing when it is there already.
5. pgTAP `153_clips.test.sql`: the secret in every state, `more_seconds`, both answers of "Who sent it?", fewer than 12 songs, a sealed letter's song never drawn.

## Android

1. Cards "Guess the song" and "Who sent it?" under Beyond games.
2. `ClipPlayer` on top of M21C's `SongPlayers`: start, stop at the player's own position, 5 more seconds. The embedded players lie behind the record player until the reveal; web views need a size and stay attached, or they stop.
3. Start point: a bar with the song's length and a handle, "Play from here", length chips. Without a known length, minutes and seconds.
4. The mini player, Flove's own notifications and the last-played song in Our songs show no title while a round is open.
5. "No peeking at the notification" when the Spotify app plays, and "Play it through YouTube" for the sender when there is a match.
6. "Who sent it?" as in the mockup: play, two avatars, three months, next; the result with the lines written back then.
7. The next free Room version.

## Strings

EN and DE for all steps, feed and push. Words of `13-explore-games.md` §14.

## Tests

- Unit: clip timing with fake players (late start, buffering, a pause in between), which way each side has, no title in any state before the guess, the draw of five.
- Screenshots, modern-en and small-de: pick the clip, listen and guess, reveal, "Who sent it?" question and result.

## Acceptance criteria

- The partner hears the chosen seconds and no more, and Flove shows the title only after the guess.
- It works between a phone with Spotify Premium and one without Spotify.
- "Who sent it?" gives both the same five songs, and neither sees the other's answers first.

## Phone test script

1. Explore → Guess the song → pick one from Our songs → 10 seconds from the chorus → listen → send.
2. Partner: push → Play → the clip stops by itself → "Give me 5 more seconds" → guess.
3. The same with a YouTube song, and with Spotify disconnected on one phone.
4. Look at the lock screen while a Spotify clip plays, and say in the PR whether it spoils the fun.
5. "Who sent it?": both play, then compare.

## Setup by Burak

Nothing new. Both phones need what M21C needs.

## Test partner bot (from M04A)

"Send a song clip", "Guess my clip", "Play Who sent it?". pgTAP cases.
