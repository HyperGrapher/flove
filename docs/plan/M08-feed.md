# M08: Partner feed

**Goal:** the Feed tab shows everything the partner does as one timeline, with filters (Needs you, Unread, Include mine, types, time), a floating date pill while scrolling, unread handling and a tab badge.

**Depends on:** M07. **Branch:** `m08-feed`.

**Read first:** `docs/design/05-feed.md` (all), mockup `08-feed.html`, `03-design-system.md` (chips, glass, `DateDivider`).

## Scope

**In:** `feature/feed`, `FeedRepository` with Paging 3 + RemoteMediator into Room, `mark_feed_read(ids)` and `mark_all_feed_read()` RPCs, "Needs you" computation for existing types (`question_answered`, `thread_message`), filter sheet, persisted filters, date pill, collapse of thread messages, Feed tab badge (Needs you count), live insertion with "New activity" pill, row rendering for all types that exist so far, locked strip for hidden content, deep navigation from rows.

**Out:** rows for future types (each later milestone adds its rows and "Needs you" rule to the feed and to `05-feed.md`).

## Backend

- `mark_feed_read(ids uuid[])`, `mark_all_feed_read()`; `feed_page(before timestamptz, limit int, include_mine bool)` or plain PostgREST select with RLS (prefer plain select; add an index `feed_events(couple_id, created_at desc)`).
- pgTAP `050_feed.test.sql`: only own couple's events; read marks only for me; non-member sees nothing.

## Android

1. Room: `FeedEventEntity`, `FeedReadEntity`, and lookup tables reused from features (my answers). A `FeedQuery` builds `Flow<PagingData<FeedItem>>` honouring filters; "Needs you" evaluated per row by rules in one place (`NeedsYouRules`) with unit tests per type.
2. UI: top bar with "Mark all as read" menu; chips row (All, Needs you n, Unread n, Include mine); filter button with dot when active → `FloveBottomSheet` with type multi-select and time range; list grouped by couple day with `DateDivider`; floating `GlassSurface` date pill (shows on scroll, fades 1.2 s after stop); rows per `05-feed.md` §2 including Needs you gradient edge and button; empty and filtered-empty states.
3. Tapping a row: mark read (optimistic), navigate via `DeepLinkRouter`.
4. Tab badge: Needs you count from a Room `Flow`.
5. Live: new events via Realtime/FCM land in Room; if scrolled down, show "New activity" pill.
6. Persist filters in DataStore per user.

## Strings

Feed row templates for existing types, filter names, time ranges, empty texts, date divider words (Today, Yesterday): EN/DE with plurals.

## Tests

- Unit: grouping by day, thread collapse (30 min window), each Needs you rule, filter combos, date pill visibility logic, relative time formatting EN/DE.
- Screenshot: feed mixed (modern-en, small-de), Needs you filter, Unread filter, filter sheet, empty, filtered empty, date pill visible.

## Acceptance criteria

- Partner actions appear at the top live; Needs you rows have a clear action; badge count matches the Needs you filter.
- Scrolling shows the date pill; rows are grouped by day.
- Opening a row clears its unread dot on this phone only.

## Phone test script

1. Girlfriend answers two questions and sends a thread message → Burak's Feed tab shows a badge; the Feed lists them under "Today", the answers marked "Needs you" with "Answer".
2. Tap "Answer" → opens the question; after answering, the row is no longer "Needs you".
3. Toggle "Include mine": your own answers appear.
4. Filter sheet → only Questions → only question rows. Clear filters.
5. Scroll down quickly: a date pill floats under the top bar and fades after you stop (more visible after a few days of use).

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): `respond_pending` for everything in "Needs you". Register the handler in `dev_partner_act` (not in `dev_partner_do_everything`, see D-92), add the button to the Test partner screen (enable the one marked "available from M08"), add a pgTAP case, and mention it in the PR.
