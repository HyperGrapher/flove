# M10: Shared streak, Us tab, the Jar

**Goal:** the couple's shared streak (both did something today) with weekly freezes, the Us tab as the couple's home base, and the Jar of appreciations.

**Depends on:** M09. **Branch:** `m10-streak-us`.

**Read first:** mockups `14-us.html`, `04-home.html` (streak in hero); `02-backend.md` §4.6; `07-premium.md` (freezes); `05-feed.md` (streak rows).

## Scope

**In:** streak tables, triggers from answers/ratings (game turns hook added in M14), `streak-close-days` cron, `streak_state()` RPC, milestones and freeze events, `feature/us` (Us tab with couple header, streak card and week strip, stats, tiles), Jar screen, streak in the Home hero, stats RPC.

**Out:** tiles for Letters/Calendar/Location (added by their milestones), Settings screen (M17; the Settings tile opens the temporary menu screens until then).

## Backend

1. Tables from §4.6; triggers on `answers` and `day_ratings` insert upsert `couple_activity` and call `private.refresh_streak`.
2. `streak-close-days` every 15 min for couples whose day ended: done / frozen (consume freeze) / missed; refill freezes Monday (1 free, 2 premium); `streak_milestone` at 7, 30, 100, 365; `streak_freeze_used` event.
3. `streak_state()` returns current, longest, freezes left, last 7 days statuses, today's progress (me done, partner done). `couple_stats()` returns counts (questions revealed, ratings together, memories, letters, dates) as available.
4. pgTAP `070_streak.test.sql`: both needed for a day; freeze use; reset; refill per ISO week and per premium; milestones once; timezone and day start edges.

## Android

1. Home hero shows the flame and current count; tap opens Us.
2. **Us tab**: couple header, streak card (`warm` gradient, count, 7-day strip with done/frozen (sky)/missed/today, "1 freeze left this week", hint "Both of you answer or rate today to keep it"), stats grid, tiles (Jar, Premium, Settings now; others later).
3. **Jar**: grid of notes newest first, heart button, add-note sheet (from M09), empty state with jar art placeholder.
4. Feed rows for streak events; celebration (heart burst) when opening the app after a milestone.

## Strings

Streak, stats, Jar texts, week day initials (from locale, not hard-coded), EN/DE.

## Tests

- Unit: week strip mapping, "today" hint logic, milestone celebration shown once.
- Screenshot: Us (fresh couple, active streak with a frozen day, premium with 2 freezes), Jar (empty, filled), Home hero with streak. modern-en + small-de.

## Acceptance criteria

- Streak increases only when both acted on a couple day; a missed day uses a freeze; with no freeze it resets.
- Us tab and Jar match the mockup layout.

## Phone test script

1. Day 1: both answer at least one question → next day the Us streak card shows 1 and a filled day.
2. A day where only one of you acts → next day it shows a blue frozen day and "0 freezes left".
3. Open the Jar from Us → the appreciations from M09 are there; heart one → the sender sees "hearted" in the feed.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): nothing to act; the streak follows both partners, so the bot's daily answers keep it alive via `do_everything`. Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M10"), add a pgTAP case, and mention it in the PR.
