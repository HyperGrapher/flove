# M09: Tonight's ritual, moods, appreciations, nudges

**Goal:** the evening ritual (day rating, one line) with the reveal rule, Share your feeling on Home (any time of day, expires after 12 hours or at day end; review 2026-12-19), appreciations, and the one-tap "thinking of you" nudge.

**Depends on:** M08. **Branch:** `m09-tonight`.

**Read first:** mockups `07-tonight.html`, `04-home.html` (mood, tonight, thinking of you, hero heart); `02-backend.md` §4.5; `05-feed.md` (mood, ritual, appreciation, nudge rows); `09-notifications.md` §6 (ritual reminder).

## Scope

**In:** tables and functions from §4.5, `ritual-reminder` cron, `feature/rituals` (Tonight screen, Appreciation composer sheet, Jar data source used in M10), Home cards (partner mood, Tonight status, Thinking of you), hero heart nudge with toast, feed rows + Needs you rule (`day_rated`), push keys for all new types, notification prefs entries for new types, ritual reminder time setting in the temporary notification settings.

**Out:** the Jar screen (M10), mood-based letter delivery (M12 hooks into `mood_set`), widgets (M17).

## Backend

1. Migration: `moods`, `day_ratings`, `appreciations`, `nudges` with RLS and the reveal rule on `day_ratings`.
2. Functions: `set_mood`, `rate_day`, `send_appreciation` (free limit 5/day; premium unlimited), `heart_appreciation`, `send_nudge` (20/day, 30 s apart), `tonight_state()` (my rating, partner rated yes/no, partner rating if revealed, partner current mood).
3. Events: `mood_set`, `day_rated`, `ritual_completed`, `appreciation_sent`, `appreciation_hearted`, `nudge_sent`; push types per `05-feed.md`; `nudge_sent` uses the `nudges` channel.
4. `ritual-reminder` job: every 15 min, users whose `ritual_reminder` time (in their timezone) just passed and who have not rated today get a `reminders` push (outbox row without a feed event, kind `ritual_reminder`).
5. pgTAP `060_rituals.test.sql`: reveal rule, one rating per day and lock after partner rated, limits (free vs premium), nudge spacing, reminder selection.

## Android

1. **Tonight screen**: night gradient; `MoodGrid` + optional note; `HeartRating` with word; one-line field; partner card locked (scrim + lock on all APIs; true blur only API 31+) until I rate, then revealed with a small animation; `Violet` Save button; moon art placeholder.
2. **Home**: Partner mood card (latest mood, time ago, "Ask how they are" → nudge), Tonight card (states: not rated, waiting for partner, both done), Thinking of you row, hero heart nudge (haptic + toast "Deniz will feel this"). Two cards stack on compact width.
3. **Appreciation sheet** from Home and Us later: text (max 280), send, limit sheet when reached.
4. Feed rows for new types; `NeedsYouRules` for `day_rated`.
5. Notification settings: add types; ritual reminder time picker (default 21:00, off option).

## Strings

Moods already exist (M01); tonight texts, rating words, reminder copy ("How was your day? Deniz is waiting to see your rating" only when partner rated), appreciation and nudge texts, feed and notification keys: EN/DE.

## Tests

- Unit: Tonight state machine, locked/revealed logic, Home card states, nudge throttle feedback.
- Screenshot: Tonight (empty, filled, partner locked, partner revealed), Home with mood/tonight/nudge cards (modern-en, small-de, compact stacking), appreciation sheet, limit sheet.

## Acceptance criteria

- Rating reveal works both ways; partner mood appears on Home live.
- Nudge arrives as a vibrating notification; spam is limited kindly.
- Ritual reminder arrives at the set time only if not rated.

## Phone test script

1. Burak opens Tonight from Home, picks "Tired", rates 3 hearts ("Okay"), writes a line, saves. Girlfriend's Home shows Burak's mood "Tired".
2. Girlfriend opens Tonight: Burak's rating is hidden behind a lock until she rates; after saving, both see both ratings.
3. Tap the heart on the Home hero → the other phone vibrates with "Burak is thinking of you".
4. Send 6 appreciations in a day without test premium → the 6th shows the friendly limit sheet; with test premium it goes through.
5. Set the ritual reminder to 2 minutes from now on one phone, don't rate → reminder arrives; rate first on the other day → no reminder.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): appreciation, nudge, and the partner's Tonight (mood, rating, one line). Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M09"), add a pgTAP case, and mention it in the PR.
