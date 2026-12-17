# M12: Open When letters

**Goal:** partners write letters that stay sealed on the server until a date, a mood, or "any time" the receiver chooses, and opening one feels special.

**Depends on:** M11. **Branch:** `m12-letters`.

**Read first:** mockup `13-letters.html`; `02-backend.md` §4.8; `05-feed.md` (letter rows); `07-premium.md` (letter limits).

## Scope

**In:** `letters` + `letter_bodies`, functions (`create_letter_draft`, `update_letter_draft`, `seal_letter`, `open_letter`, `letter_list()`), delivery by `deliver-letters` cron and by `set_mood` hook, photo (premium) in `couple-media/{couple_id}/letters/`, `feature/letters` (Letters list: to me / from me, locked countdowns, openable glow; Write sheet with occasions; Writer; Letter view with open animation), Us tile, feed rows, pushes.

**Out:** letters to self, scheduled sending from the sender's phone (the server delivers), letter replies other than the standard thread (use `thread_messages` with `subject_type = 'letter'`).

## Backend

1. Migration from §4.8; RLS: receiver never selects `letter_bodies` before `delivered`. Drafts visible only to the sender.
2. Occasion presets (keys, localized in the app): `date`, `feel_sad`, `miss_me`, `cant_sleep`, `anniversary`, `anytime`. Mood triggers map: `feel_sad` → moods `sad`, `bad_day`; `miss_me` → `miss_you`; `cant_sleep` → `cant_sleep`.
3. `seal_letter`: free max 3 sealed-and-undelivered letters per sender; photo only premium. `deliver-letters` every 5 min for `date` letters; `set_mood` trigger delivers matching mood letters (one at a time, oldest first).
4. Events: `letter_sealed` (receiver sees a sealed letter is waiting, no body), `letter_delivered`, `letter_opened`.
5. pgTAP `090_letters.test.sql`: body hidden before delivery even with a direct select; sender reads own; limits; mood delivery; date delivery; open only by receiver.

## Android

1. Letters list (peach world): sections "For you" and "From you"; sealed ones show countdown ("Opens in 3 days") or condition ("Opens when you feel sad"); delivered unopened ones glow and float; opened ones normal. Empty state with envelope art placeholder.
2. Trust line: "Flove keeps the text sealed until it's time."
3. Write: sheet with occasions → Writer (title, body up to 5000 with counter, date-time picker for `date`, optional photo premium) → Seal confirm ("You can't edit after sealing").
4. Letter view: envelope open animation (shapes, 1 s), body with comfortable reading typography, photo, thread.
5. Us tile "Letters" with count of letters waiting for me.

## Strings

Occasion names and descriptions, countdown texts with plurals, letter screens: EN/DE.

## Tests

- Unit: countdown formatting, list grouping and states, seal validation.
- Screenshot: list (mixed states), write sheet, writer (long German text), letter view, limit sheet. modern-en + small-de.

## Acceptance criteria

- A date letter set 10 minutes ahead is delivered by the server and can be opened; before that the receiver cannot see the text in any screen or API response.
- A "when you feel sad" letter is delivered the moment the receiver sets the mood Sad.

## Phone test script

1. Burak writes a letter "Open when you can't sleep" and seals it. Girlfriend sees a sealed letter "Opens when you can't sleep" in Letters (Us → Letters), no text.
2. Girlfriend sets her mood to "Can't sleep" in Tonight → notification "A letter from Burak is ready" → open with the animation.
3. Burak writes a date letter for 10 minutes from now → it appears as "Opens in 10 minutes", then becomes openable.
4. Without test premium, try to seal a 4th waiting letter → limit message.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): send a letter (sealed, timed or mood delivery). Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M12"), add a pgTAP case, and mention it in the PR.
