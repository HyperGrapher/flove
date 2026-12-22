# M13: Shared calendar

**Goal:** a shared calendar with real date and time pickers, a "next time together" countdown, reminders that fire, and birthdays and the anniversary added automatically.

**Depends on:** M12. **Branch:** `m13-calendar`.

**Read first:** mockup `15-calendar.html`; `02-backend.md` §4.9; `04-screens.md` (Calendar); `05-feed.md` (calendar rows); `09-notifications.md` (reminders channel).

## Scope

**In:** events tables and functions, auto events (birthdays need `profiles.birthday`, collected by a small "Your birthday" prompt card on the Calendar screen, and editable in Settings in M17; onboarding stays at 4 steps), `events_between`, `next_together`, `event-reminders` cron, `accept_invite` creating auto events, `feature/calendar` (month view, day list, event detail, editor, responses), Home "Next together" countdown card, Reveal "Make it a date" action, Us tile, feed rows and Needs you (respond to an event).

**Out:** device calendar sync (could come later), recurring rules beyond weekly/monthly/yearly.

## Backend

1. Migration from §4.9 with RLS (members read; creator edits; auto events editable only for `hidden`).
2. `create_event`, `update_event`, `delete_event`, `respond_event(id, status)`, `set_birthday(date)`, triggers for auto events on pairing, birthday change and `together_since` change.
3. `events_between(from date, to date)` expands recurrences in the couple's timezone; `next_together()`.
4. `event-reminders` job: for occurrences in the next 10 minutes whose reminder offset is due, insert outbox rows (both attendees) deduped by `event_reminders_sent`.
5. pgTAP `100_calendar.test.sql`: recurrence expansion incl. month ends and Feb 29, DST change week in `Europe/Berlin` and `Europe/Istanbul`, reminders once, auto events no duplicates, hidden auto events stay hidden.

## Android

1. Calendar screen: "Next time together" countdown card (days/hours, "Today!" state), month grid (locale week start) with coloured dots by kind, day list with event rows (time, title, attendee avatars), FAB-like add button, birthday prompt card when mine is missing.
2. Event editor: title, notes, all-day toggle, Material 3 DatePicker and TimePicker (24 h by device setting), end time optional, kind, "We'll be together", who's in it, recurrence, reminders (multi), save. Validation (end after start).
3. Event detail: info, responses (Yes / Maybe / No for the partner), edit/delete for creator, hide for auto events.
4. Home "Next together" card; Reveal "Make it a date" prefills the editor.
5. Feed rows: `event_created` (Needs you: respond), `event_updated`, `event_response`.

## Strings

Calendar texts, kinds, recurrence, reminder offsets ("1 hour before" with plurals), countdown: EN/DE.

## Tests

- Unit: countdown formatting, month grid building for `en` (Sunday or Monday by locale) and `de` (Monday), editor validation, timezone display.
- Screenshot: Calendar (month with dots, empty), editor (all-day, timed), detail with responses, Home countdown card. modern-en + small-de.

## Acceptance criteria

- An event 15 minutes ahead with a 10-minute reminder notifies both phones once.
- Birthdays and the anniversary appear yearly and the countdown on Home uses the next "together" event.

## Phone test script

1. Calendar → add your birthday on the prompt card → it appears on the calendar and on your partner's.
2. Create "Dinner" in 15 minutes, "We'll be together" on, reminder 10 minutes → Home shows "Next together: 15 min"; 10 minutes before it starts, both phones get a reminder.
3. Partner opens the Feed → "Burak planned Dinner" with "Respond" → Yes → Burak sees the response.
4. Check that the month grid starts on Monday in German.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): add a calendar event, birthday and next-together date. Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M13"), add a pgTAP case, and mention it in the PR.
