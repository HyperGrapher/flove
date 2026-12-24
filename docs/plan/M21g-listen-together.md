# M21G: Listen together

**Goal:** press Play once and both hear the same song at the same moment, in two countries, each in their own Spotify.

**Depends on:** M21B (Spotify as the player) and M21C (search for the next songs). **Branch:** `m21g-listen-together`. PR title `M21G: Listen together`.

**Read first:** `docs/design/14-music.md` §8, §5.6, §5.8, mockups `docs/mockups/music/index.html`, group M21G, `13-explore-games.md` (presence and the `games:` channel), D-S10.

## Scope

**In:** inviting, joining, one shared song after the other, pause, seek, next, leaving, staying in step, flying hearts, a list for the evening ("Up next") from Our songs or search.

**Out:** voice or video calls, more than two people, any sound sent between the phones.

## Backend

1. Migration: `listen_sessions` (one per couple) and `listen_queue`; functions `invite_listen`, `join_listen`, `set_listen_state` (play, pause, seek, next, with the server's time), `queue_listen`, `leave_listen`, `server_time()`. An invitation ends after 15 minutes, a session 2 minutes after the last phone left.
2. Private Realtime channel `listen:<couple_id>` with policies like `games:<couple_id>`. A broadcast only says "read again"; hearts are broadcasts without a row.
3. Feed and push `listen_invite`, one push per 15 minutes.
4. pgTAP `155_listen_together.test.sql`: only the couple, the last change wins, invitation end, channel policy for a stranger and a former partner.

## Android

1. `ServerClock`: five calls, the fastest answer counts, again after a network change.
2. `ListenSession` on top of `PlaybackController`: where the song should be, start with `seekTo`, correction from 1.5 seconds on and at most every 10 seconds, waiting when the other phone still loads ("Deniz is almost there").
3. The page as in the mockup, a small state in the mini player, a banner for an invitation while Flove is open.
4. Without Spotify Premium on one side (`music_people`): the page of §8.7, said before inviting and before joining. A change made in Spotify itself (pause, next) counts like one made in Flove.
5. Audio focus and calls pause only my side; coming back jumps to the right place.
6. The next free Room version, if a table is needed at all.

## Strings

EN and DE for invitation, page, states and errors.

## Tests

- Unit: clock from uneven answers, position after pause and seek, when to correct and when not, both press Next at once, one side offline for 20 seconds, a pause made in Spotify, one side without Spotify Premium.
- Screenshots, modern-en and small-de: invite, joining, together, without Spotify Premium, waiting, the partner left.

## Acceptance criteria

- Two phones next to each other are less than 2 seconds apart after 10 seconds.
- Pause on one phone pauses the other within a second on a normal connection.
- Leaving never stops the other person's music.

## Phone test script

1. A song → Listen together. Partner: push → Join. Hold both phones to your ears, or on a call: how far apart are they?
2. Pause, seek, next, from both sides.
3. Hearts.
4. Pause from Spotify's notification: the other phone follows.
5. Airplane mode for 20 seconds on one phone, then back.
6. The real test: from two countries, on a call.

## Setup by Burak

Nothing new.

## Test partner bot (from M04A)

"Invite me to listen", "Join my invitation", "Pause", "Next song". pgTAP cases.
