# M21D: Hum it

**Goal:** hum a song for up to ten seconds, and let your partner guess it. Own voices, no music service.

**Depends on:** M21A (Our songs). Not on M21B or M21C. **Branch:** `m21d-hum-it`. PR title `M21D: Hum it`.

**Read first:** `docs/design/14-music.md` §6 and §7, mockup `music/hum.html` (six steps), `13-explore-games.md` §2, §11 and §14, `02-backend.md` §4.8 (how letters hide their body) and §4.12, D-S04, D-S07, D-S08.

## Scope

**In:** recording, upload, sending, listening, hint, one guess, reveal, "Does it count?", swapping roles, saving to Our songs, taking a hum back, the weekly limit, list of past hums, feed, push, streak, export, deletion, cleanup.

**Out:** live play, speech recognition or any automatic judging beyond equal titles, links or suggestions from Spotify or YouTube anywhere in the game, longer recordings, voice messages in general, the seven game types (it is no deck game and not in their rail).

## Backend

1. Migration: `hums`, `hum_secrets`, `songs.hum_id`, `'hum'` as a service of `songs`, thread and feed types (§4.5), functions of §6.1, `private.hum_week_limit()` = 3.
2. **The secret:** the guesser reads title, artist and hint from no table, payload, error or list before the guess. `guess_hum` answers with the title.
3. Bucket `couple-audio`, private, `audio/mp4`, 1 MB, policies of §6.2. `send_hum` checks that the object exists, belongs to the hummer and has the right type and size.
4. `account_files`, `purge_orphans`, `export_my_data` and the function `export-data` learn the bucket. Job `hum-cleanup`, daily: list recordings of rounds done 30 days ago that nobody saved; `purge-files` deletes them through the storage API and the row gets `audio_deleted_at`.
5. Sending and guessing call `private.note_activity(…, 'game')`.
6. pgTAP `152_hum.test.sql`: the secret in every state, storage rules (partner before and after sending, stranger, former partner), one guess, equal titles ("The Second Sunday!" = "second sunday"), only the hummer judges, save by both, delete after save, the week's limit at the couple's Monday and none with Flove Premium, cleanup, export without the partner's voice, account deletion.

## Android

1. New module `feature:hum`. Card "Hum it" under Beyond games (`feature:explore`), chip "Hums" and "Hum a song" in Our songs.
2. `HumRecorder` around `MediaRecorder` (§6.2), level for the drawing from `getMaxAmplitude`, stopped by time, tap, `onStop` and lost audio focus. `HumPlayer` around `MediaPlayer` with a signed address.
3. `RECORD_AUDIO` in the manifest, `android.hardware.microphone` with `required="false"`. The permission is asked for on the first tap on Record only; the denied state has a way to the settings.
4. Upload worker like `MemoryUploads`: survives leaving the app and a lost connection; the sheet says "Sending…"; files of drafts older than a day are removed at start.
5. The six steps as in the mockup, with the motions of `13-explore-games.md` §11 (heart burst, sparkle), still with animations off.
6. Room 16 to 17, or the next free version if M21B is merged first.
7. TalkBack: the drawing is one element ("Recording, 9 seconds"), time is announced at the end of a recording.

## Strings

EN and DE for all six steps, permission, limits, feed and push. Words of `13-explore-games.md` §14: never "wrong".

## Tests

- Unit: recorder rules with a fake (10 seconds, interruption, too short), state per role, limit message, upload retry.
- Screenshots, modern-en and small-de: the six steps, denied permission, weekly limit, hum in Our songs, "You got it".
- Recording and sound can't be tested in the sandbox; they are on the phone test.

## Acceptance criteria

- The partner hears the hum on another phone, guesses once, and only then sees the title.
- Nothing records before a tap or after leaving the page.
- Deleting a hum removes the sound from both phones and from storage.
- The game shows no name, link or logo of a music service.

## Phone test script

1. S7: Explore → Hum it → Hum a song. Flove asks for the microphone now, not earlier. Hum, stop, listen, type the title and a hint, send.
2. Partner: push → listen → "Show the hint" → guess. The title appears.
3. S7: "… guessed" → Does it count? → "So close". The partner gets a note.
4. Partner: "Your turn to hum", and you guess the exact title: hearts at once.
5. Keep one in Our songs and play it there. Then the hummer removes it: the sound is gone on both phones.
6. During a recording press Home, and once let a call come in: the recording stops and nothing is sent.
7. Send four in one week without test premium: the fourth shows the limit. With test premium it goes.
8. Say no to the microphone: guessing still works.

## Setup by Burak

Nothing.

**Your choice before this milestone (D-S07):** 3 hums a week free, no limit with Flove Premium. Say so if you want another number, or no limit at all.

## Test partner bot (from M04A)

"Hum something" (a short tone sequence made in code, like `DevSamplePhoto`, uploaded by the app), "Guess my hum" (right and wrong), "Judge my guess". pgTAP cases.
