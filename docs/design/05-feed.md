# The partner feed

Mockup: `docs/mockups/08-feed.html`. Built in M08 on top of the `feed_events` table from M07. The old "Activity" tab was a notification list; the Feed is one timeline of everything the partner does (and optionally my own actions), newest first, grouped by couple day.

## 1. Event types

Each event has a `type`, an `ActivityType` (colour and icon from `03-design-system.md`), whether it is shown in the feed, whether it pushes, and whether it can be a "Needs you" item. Every type that a later milestone adds must be added to this table in that milestone's PR.

| `type` | Activity | In feed | Push | Needs you? | Opens | Milestone |
|---|---|---|---|---|---|---|
| `paired` | nudge | yes | yes | no | Home | M04 |
| `question_answered` | question | yes | yes (max 1 per day per couple, see 09) | yes, if I have not answered that question and its day is today or yesterday (D-86) | Questions / Reveal | M05 |
| `questions_completed` | question | yes | yes | no | Reveal list | M05 |
| `thread_message` | question / ritual / game / letter / memory | yes (grouped, see §4) | yes | yes, if unread | Thread | M05 |
| `new_day` | question | no (silent) | yes ("New questions are here") | no | Questions | M07 |
| `mood_set` (payload `mood`; the push names it: "Deniz is feeling tired") | mood | yes | yes | no | Home | M09 |
| `mood_cleared` | none | no (silent) | no | no | none | M09 |
| `feeling_asked` | mood | yes | yes ("Deniz wants to know how you're feeling") | yes, until I share a feeling after it, for at most 12 hours | Home with the feeling sheet | M09 |
| `day_rated` | ritual | yes | yes | yes, if I have not rated that day | Tonight | M09 |
| `ritual_completed` | ritual | yes | no | no | Tonight | M09 |
| `appreciation_sent` (payload `body`: the text, shown as a quote with "Heart it" for the recipient) | appreciation | yes | yes | no | Feed until the Jar (M10) | M09 |
| `appreciation_hearted` | appreciation | yes | no | no | Jar | M09 |
| `nudge_sent` | nudge | yes | yes (vibrate) | no | Home | M09 |
| `streak_milestone` | ritual | yes | yes | no | Us | M10 |
| `streak_freeze_used` | ritual | yes | no | no | Us | M10 |

Streak rows: `streak_milestone` (payload `{days}`) opens Us; the row reads "Your streak reached N days" (plural by locale). `streak_freeze_used` (payload `{day}`) reads "A freeze kept your streak going". Both use the amber streak colour and the flame icon.
| `memory_created` | memory | yes | yes | yes, until I add my side | Memory | M11 |
| `memory_side_added` | memory | yes | yes | no | Memory | M11 |
| `memory_side_asked` (payload `title`) | memory | yes | yes (own push) | yes, until I add my side | Memory | M11 |
| `memory_photo_added` | memory | yes (one row per photo batch) | no | no | Memory | M11 |
| `letter_sealed` | letter | yes ("Deniz sealed a letter for you") | yes | no | Letters | M12 |
| `letter_delivered` | letter | yes | yes | yes, until opened | Letter | M12 |
| `letter_opened` | letter | yes | no | no | Letters | M12 |
| `event_created` / `event_updated` (payload `title`) | calendar | yes | yes, to the attendees; a new "Just me" event also tells the partner (D-206) | yes, if I am an attendee who has not answered and it starts no more than a day ago (D-184) | Event | M13 |
| `event_response` (payload `title`, `status`) | calendar | yes | no | no | Event | M13 |
| `event_reminder` | calendar | no | yes, to the attendees | no | Event | M13 |
| `event_changed` (silent, no payload) | calendar | no (refresh only; the app does not show it) | no | no | none | M13 |
| `game_turn` (payload `round_id`, `type`, `deck`) | game | yes ("Deniz played Little Things. Your turn") | yes | yes, while it's my turn in an open round | Round | M14 |
| `game_finished` (same payload) | game | yes ("Little Things is ready to reveal") | yes, to the partner who finished first | yes, until I opened the reveal | Round (reveal) | M14 |
| `game_nudge` | game | yes | yes | no (the `game_turn` row already is) | Round | M14 |
| `game_reaction` | game | yes (one row per round in 30 minutes) | no | no | Past round | M14 |
| `game_experiment_set` | game | yes (names the area, never the wish) | no | no | Past round | M15 |
| `game_changed` (silent, payload `round_id`) | game | no (refresh only; the app does not show it) | no | no | none | M14 |
| `game_experiment_set` | game | yes ("You're trying: time just for us") | no | no | Learned | M15 |
| `checkin_done` (payload `both`; never an answer) | ritual | yes | yes | yes, until I finished mine, and again until I opened both | CheckIn | M16 |
| `date_idea_match` (payload `title`) | game | yes | yes | no | DateIdeas | M16 |
| `bucket_item_added` / `bucket_item_done` | memory | yes | no | no | BucketList | M16 |
| `extras_changed` (silent) | game | no (refresh only; the app does not show it) | no | no | none | M16 |
| `couple_settings_changed` (day start, start date, time zone) | nudge | yes | no | no | Settings | M17 |
| `location_consent_changed` | location | yes | a yes and a reminder; a no is silent (D-271) | yes, the newest one while my partner said yes and I have not answered | Location | M20 |
| `place_arrive` / `place_leave` | location | only for the one who chose the place (`only_for`, D-327) | yes | no | Map | M20 |
| `trip_arrived` | location | yes | yes | no | Map | M20 |
| `trip_started` | location | no (push only) | yes, once per trip, not when we are together (D-328) | no | Map | M20 |
| `trip_near` | location | no (push only) | yes, once per trip | no | Map | M20 |
| `location_changed` (silent: a pause, a trip, a place) | location | no (refresh only) | no | no | none | M20 |
| `song_shared` (payload `today`; never a title) | music | yes | yes, once per person and couple day | no | Song | M21A |
| `song_reacted` (payload `reaction`) | music | yes | no | no | Song | M21A |
| `songs_changed` (silent; also when a Song of the moment changes) | music | no (refresh only) | no | no | none | M21A |
| `our_song_set` | music | yes | yes | no | Song | M21C |
| `round_sent` (payload `kind`: hum or clip; never a title) | music | yes | yes | until I guessed | Round | M21D, M21E |
| `round_guessed` (payload `kind`, `verdict` when it is settled: `yes`, `gave_up`) | music | yes | yes | until I said whether it counts | Round | M21D, M21E |
| `round_judged` (payload `kind`, `verdict`: `yes`, `close`, `no`) | music | yes | yes | no | Round | M21D, M21E |
| `who_started` (payload `round_id`) | music | yes | yes | no (Explore shows a badge) | Who sent it? | M21E |
| `who_answered` (payload `round_id`) | music | yes | yes | no | Who sent it? | M21E |
| `listen_invite` | music | yes | yes, once in 15 minutes | yes, for 15 minutes | Listen together | M21G |
| `listen_joined` | music | yes | yes | no | Listen together | M21G |
| `listen_changed` (silent: "read the session again") | none | no | no | no | none | M21G |
| `premium_changed` | nudge | yes ("Your Premium plan changed") | yes | no | Premium | M06 / M24 |

A "Just me" event's rows carry `just_me` in the payload. The partner reads "Deniz added Dentist (just for Deniz)" with an Open button, never Respond or Needs you (D-206).

One event counts once in Needs you: only its newest asking row. An event opened from a reminder names the occurrence's day.

Calendar rows: "<name> planned <title>" and "<name> changed <title>"; "<name> said Yes|Maybe|No to <title>". A "me" event is in the feed of both partners; planning it pushes nothing, and its reminder goes to its creator (D-181).

`payload` holds only what a row needs to render without extra fetches and never secrets: for example `{ "question_key": "q.en.dream_trip", "kind": "guess" }`, `{ "mood": "tired" }`, `{ "title": "Picnic" }`. Hidden content is never in the payload (no answer values, no letter text, no partner rating).

## 2. Rows

Each row: `IconTile` in the type colour, one line of text built from a string resource and the payload (for example `feed_question_answered` = "%1$s answered “%2$s”"), a relative time ("2 h", "Yesterday 21:40"), an unread dot, and a chevron. Some rows have extras:
- Mood rows show the mood icon and label.
- Memory rows show a 48 dp photo thumbnail.
- **Locked** content (answer not revealed, partner rating before I rate, sealed letter): a dashed violet strip "Answer to see theirs" with a lock. The feed never spoils a reveal.
- **Needs you** rows get a `love` gradient left edge (3 dp) and one clear `Small` button ("Answer", "Rate your day", "Your turn", "Open").

Tapping a row marks it read and opens its subject (see "Opens" above).

## 3. Filters

- Chips row: **All**, **Needs you** (count), **Unread** (count), **Include mine** (toggle chip, off by default).
- A filter button (sliders icon) opens a sheet: activity types (multi-select of the 11 types), and time (Today, This week, This month, All). Active filters show as a dot on the button and a "Clear" link.
- Filters persist per user in DataStore.
- The Feed tab badge shows the **Needs you** count, not the unread count.

## 4. Grouping and the date pill

- Rows are grouped by couple day with a sticky-looking divider ("Today", "Yesterday", "Tuesday 8 December", localized with `DateTimeFormatter.ofLocalizedDate` patterns from `08-i18n.md`).
- Consecutive `thread_message` events on the same subject within 30 minutes collapse into one row ("Deniz sent 3 messages about “Dream trip”").
- **Floating date pill:** while the list is scrolling, a `GlassSurface` pill under the top bar shows the day of the first visible row; it fades in on scroll start and fades out 1.2 s after scrolling stops. Implementation: `LazyListState.firstVisibleItemIndex` mapped to the row's day through a precomputed index; `snapshotFlow { isScrollInProgress }` drives visibility. The day dividers remain as normal list items.

## 5. "Needs you" and unread rules

"Needs you" is computed, not stored, so it can never go stale:
- Each feed row joins against current state in Room (for example "has my answer for that question been stored?"). The rules per type are the "Needs you?" column above.
- Implementation: `FeedRepository` exposes `Flow<List<FeedItem>>` built by a Room query over `feed_events` plus small lookup tables (my answers, my ratings, my memory sides, letter opened flags, game turns). Each feature milestone that adds a "Needs you" rule adds its lookup to this query and a unit test.
- Unread = no `feed_reads` row for me. Opening a row writes a read (optimistic in Room, then `mark_feed_read(ids)` RPC in batches). "Mark all as read" in the top bar menu.
- Events I created are never unread and never "Needs you". `questions_completed` is about both of us: it shows even with "Include mine" off.
- A partner's answer is "Needs you" only for the couple's today and yesterday, and only when its daily item is known and still open on this phone (D-86). Silent events (`new_day`) are never rows.
- Reading a question (the Reveal screen) marks the feed rows about it read (D-89).

## 6. Data and paging

- On open: fetch the newest 50 events (`select ... order by created_at desc limit 50`), then page backwards on scroll with a `created_at` cursor (Paging 3 with a `RemoteMediator` writing into Room).
- New events arrive through the couple's Realtime channel or FCM; the dispatcher inserts them into Room, so the list updates live. When the list is scrolled down and new rows arrive, show a "New activity" pill that scrolls to top.
- Retention: 400 days on the server (`02-backend.md`).

## 7. Empty and error states

- Not paired: never shown (feed is behind pairing).
- No events: art + "This is where Deniz's moments show up. Start with today's questions." + button to Questions.
- Filters match nothing: "Nothing here with these filters" + "Clear filters".

## 8. Tests

- Unit: grouping by day, collapse of thread messages, every "Needs you" rule, filter combinations.
- Screenshot: feed with mixed rows (small and modern), empty, filtered empty, Needs you only, date pill visible.
- pgTAP: `feed_events` RLS (only my couple), `mark_feed_read` writes only for me, payloads never contain hidden values (test per emitting function).

Memory rows (review M11): `memory_photo_added` is written once per batch of photos, not per photo (decision D-146): `add_memory_photo` skips it when the same person already has a `memory_created` or `memory_photo_added` event for that memory in the last 30 minutes. `memory_side_asked` is written by `ask_memory_side` (at most once per 12 hours per memory) and is Needs-you for the person asked until their side exists (D-147). The feed hides rows of deleted memories only while the memory list is complete; a list at its cap of 500 keeps older rows (D-149).

Song rows (M21A): "Deniz picked today's song" or "Deniz shared a song", with cover and title read from Room, never from the payload. A song sealed in a letter writes no row. Rows of removed songs disappear. The row of a hum or a clip never names the song before the guess.

Letter rows (M12, D-159, D-161): the event's actor is the sender, so the partner is the one pushed and the one for whom the row is Needs you. `letter_delivered` is Needs you until the receiver has opened the letter, judged from the letters the phone has: only a letter that Room has as delivered to me and not opened makes the row Needs you (`FeedContext.deliveredLetterIds`, review M12 M6), so before the letter list has loaded no letter row is Needs you; an `anytime` letter writes `letter_delivered` at sealing and no `letter_sealed`. The rows show no letter text or title: "Deniz sealed a letter for you", "A letter from Deniz is ready", "Deniz opened your letter". `letter_sealed` opens the Letters list; `letter_delivered` and a letter's thread open the letter.
