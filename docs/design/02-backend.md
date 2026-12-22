# Backend: Supabase

Everything server-side lives in `supabase/` and is applied by CI (see `11-ci-cd.md`). Claude Code never changes the hosted database by hand.

```
supabase/
├─ config.toml            supabase init output (local dev settings)
├─ migrations/            timestamped SQL, forward-only, never edited after merge
├─ functions/             Edge Functions (Deno/TypeScript)
│  ├─ _shared/            auth helper, FCM client, CORS
│  ├─ send-push/
│  ├─ delete-account/
│  ├─ export-data/
│  ├─ spotify-search/     (optional, M20)
│  └─ play-billing/       (M23)
├─ tests/database/        pgTAP tests (*.test.sql), run with `supabase test db`
└─ seed.sql               local-only seed (fake users, sample content) for tests and local runs
```

## 1. Environments

| Project | Used by | When |
|---|---|---|
| `flove-dev` (Supabase free tier) | Every PR build and every `master` build until M22 | Now |
| `flove-prod` | Play Store builds | Created in M22 |

Migrations are applied to `flove-dev` by CI **when a PR is pushed** (so the PR's APK works) and again on merge (no-op). That only works because of two rules:

1. Migrations are **additive and forward-only**. To undo something, write a new migration.
2. One milestone PR is open at a time.

The free tier pauses a project after 7 days without traffic. Daily use by two testers keeps it awake; if it pauses, Burak restores it from the dashboard.

## 2. Conventions

- Schemas: `public` (tables exposed to the API, all with RLS), `private` (helper functions and internal tables, **not** exposed; `authenticated` has `USAGE` and `EXECUTE` on the helpers only so policies can call them, see D-26), `content` is not used; catalog tables live in `public` with read-only policies.
- Every table: `id uuid primary key default gen_random_uuid()` (unless a natural key fits), `created_at timestamptz not null default now()`, and `couple_id uuid not null references couples(id) on delete cascade` for couple data.
- **RLS is enabled on every table in `public`**, in the same migration that creates it. A pgTAP test asserts that (`tests/database/000_rls_enabled.test.sql` checks `pg_class.relrowsecurity` for all public tables).
- Functions that bypass RLS are `security definer`, `set search_path = ''`, fully qualify every name, check `auth.uid()` first, and are `revoke execute ... from public, anon` then `grant execute ... to authenticated`.
- Errors: `raise exception 'FLOVE:<CODE>[:detail]'` with codes `NOT_PAIRED`, `NOT_MEMBER`, `PREMIUM_REQUIRED`, `LIMIT_REACHED:<kind>`, `INVALID:<field>`, `CONFLICT`, `NOT_FOUND`, `FORBIDDEN`.
- Enums are Postgres `text` columns with `check` constraints (easier to extend than `create type`).
- Times are `timestamptz`; couple-day keys are `date`.
- Text limits: names 40, titles 80, short lines 280, answers and messages 1000, letters 5000 (check constraints).

## 3. Core helper functions (`private` schema)

| Function | Returns | Purpose |
|---|---|---|
| `private.my_couple_id()` | `uuid` or null | The caller's active couple (`couple_members` where `user_id = auth.uid() and left_at is null`). `stable security definer`. Used in almost every policy. |
| `private.partner_id(couple uuid)` | `uuid` | The other active member. |
| `private.is_member(couple uuid)` | `bool` | Caller is an active member. |
| `public.couple_today(couple uuid)` | `date` | `((now() at time zone c.timezone) - make_interval(mins => c.day_start))::date`. Exposed as RPC. |
| `public.couple_next_day_start(couple uuid)` | `timestamptz` | When the next couple day begins. |
| `public.is_premium(couple uuid)` | `bool` | See `07-premium.md`. |
| `private.emit(couple, actor, type, subject_type, subject_id, payload jsonb, silent bool default false)` | `uuid` | Inserts into `feed_events` (and so the push outbox). Only called by other functions and triggers. |

Typical policy:

```sql
create policy "members read" on public.memories
  for select to authenticated
  using (couple_id = (select private.my_couple_id()));
```

(Wrap the helper in `select` so Postgres evaluates it once per statement.)

## 4. Schema by area

Column lists are the intended shape; Claude Code may add columns or indexes but must update this file in the same PR.

### 4.1 Identity and couple (M02, M04)

```
profiles            id uuid pk = auth.users.id, display_name, avatar_path, birthday date null,
                    locale text ('en','de'), timezone text, love_language text null,
                    relationship_type text null, living_situation text null,
                    onboarding_step int default 0, is_tester bool default false,
                    last_active_at timestamptz, created_at, updated_at
couples             id, timezone text, day_start int (0..1439) default 0, together_since date,
                    status ('active','ended'), ended_at, premium_source ('none','test','play') default 'none',
                    premium_until timestamptz null, created_at
couple_members      couple_id, user_id, joined_at, left_at null   -- unique (user_id) where left_at is null
pair_invites        code text pk (6 chars, alphabet without 0 O 1 I L), created_by, expires_at (24 h),
                    used_by null, used_at null
```

Rules and functions:
- A profile row is created by a trigger on `auth.users` insert.
- `is_tester` can only be changed by the database owner (no policy allows updating it; a column-level `revoke update (is_tester)` plus the update policy's `with check` guarantees it). Burak sets it once in the SQL editor (see `docs/setup/before-you-start.md`).
- `create_invite()` returns a fresh code (cancels the caller's older open codes). Codes use `gen_random_bytes`, not `random()`.
- `preview_invite(code)` returns the inviter's display name and avatar path so the joiner can confirm "Pair with Deniz?".
- `accept_invite(code)` in one transaction: checks code is open and unexpired, neither user has an active couple, creates `couples` (timezone from the inviter's profile), two `couple_members`, marks the invite used, creates auto calendar events (once M13 exists), and emits `paired`. Rate-limited: 10 failed attempts per user per hour (`private.invite_attempts`).
- `unpair()` sets `left_at` on both members, `couples.status = 'ended'`, emits nothing to the partner feed but sends a push. Data stays readable to **neither** user through the app after unpair, except memories each author created, which each partner keeps a copy of through `export_data`. (Simple rule for v1: after unpair, an ended couple is invisible; data export is offered before confirming.)
- `profiles` select policy: own row, and the partner's row while in an active couple. Update policy: own row only.

### 4.2 Daily questions (M05, M06)

```
question_categories   slug pk, sort int
questions             id, key text unique (stable content key), category text fk, depth int (1 light, 2 medium, 3 deep),
                      kind ('guess','pick_one','yes_no','write'), premium bool, active bool, tags text[]
question_texts        question_id, locale, prompt text, options text[] null   -- pk (question_id, locale)
daily_sets            id, couple_id, day date, created_at   -- unique (couple_id, day)
daily_set_items       set_id, position int (1..4), question_id   -- pk (set_id, position)
answers               id, couple_id, set_id, question_id, user_id, choice int null, text_value text null,
                      created_at, updated_at   -- unique (set_id, question_id, user_id)
```

- Prompts address the partner with a `{partner}` placeholder; the app substitutes the partner's display name.
- `get_today_set()`: returns today's set for the caller's couple, creating it if missing (`insert ... on conflict do nothing`, then select, so two partners opening at once get the same set). Selection: 4 questions, one of each kind when possible, never repeating a question this couple has seen, mixing depth (2 light, 1 medium, 1 deep by default), skipping premium questions unless `is_premium`. When the catalog runs out, restart from the least recently used.
- `get_daily_set_of_item(p_item)`: the set (same JSON as `get_today_set`) that holds one daily item of the caller's couple, for any day; `FLOVE:NOT_FOUND` otherwise. The app uses it for rows of the feed whose question this phone never loaded. `mark_read` also marks the couple's `question_answered` and `thread_message` feed events about that subject as read for the caller.
- `submit_answer(set_id, question_id, choice, text_value)`: validates kind (choice index within options, text length 1..1000), the set belongs to the caller's couple and is today's or yesterday's set, and the caller has not answered yet. **Answers cannot be edited after the partner has answered.** Emits `question_answered` (payload: set id, question id, count answered today) and, when both have answered all four, `questions_completed`.
- **Reveal rule** (RLS on `answers`): a row is visible if `user_id = auth.uid()` **or** the caller has also answered the same `(set_id, question_id)`. Implemented with a `security definer` helper `private.has_answered(set_id, question_id)`.
- `match` is computed by the client from two revealed answers for choice kinds; `write` has no match.

### 4.3 Threads and reads (M05, reused everywhere)

```
thread_messages     id, couple_id, subject_type ('question','ritual','game','letter','memory'), subject_id uuid,
                    author_id, body text (1..1000), created_at
reads               user_id, subject_type, subject_id, last_read_at   -- pk (user_id, subject_type, subject_id)
```

- A question thread is only readable after the caller answered that question (same reveal rule, via a policy that checks the subject).
- Inserting a message emits `thread_message` (not silent) for the partner.

### 4.4 Feed and push outbox (M07, M08)

See `05-feed.md` for the event types and the "Needs you" rules.

```
feed_events         id, couple_id, actor_id, type text, subject_type text, subject_id uuid null,
                    day date (couple day), payload jsonb (small, never secret), silent bool, created_at
feed_reads          user_id, event_id, read_at   -- pk (user_id, event_id)
notification_prefs  user_id pk, types jsonb (type -> bool), quiet_start int null, quiet_end int null, ritual_reminder int null (minutes)
push_tokens         id, user_id, token text unique, device_label text, created_at, updated_at
notification_outbox id, user_id, feed_event_id null, kind text, title_key text, body_key text, body_args jsonb,
                    open_link text null, collapse_key text null, silent bool, quiet bool, dedupe_key text unique,
                    status ('pending','sending','sent','skipped','failed'), attempts int, next_attempt_at timestamptz,
                    last_error text, sent_at timestamptz, created_at, updated_at
private.push_types  type pk, title_key, body_key, open_target ('home','questions','question','premium'), with_subject
```

- `silent` on `feed_events` only means "not listed in the feed". A trigger on `feed_events` insert creates one outbox row for each partner who is not the actor when the type pushes (the Push column in `05-feed.md`, kept as the `private.push_types` table), unless the type is turned off in their prefs (then the row is `skipped`). Prefs are a `jsonb` map of push type to boolean; a missing key means on. The app writes only through `register_push_token`, `unregister_push_token`, `set_notification_prefs`, `get_notification_prefs` and `send_test_push`.
- M07 push types (`private.push_types`): `paired`, `question_answered`, `questions_completed`, `thread_message`, `new_day`, `premium_changed`. Each row names its title and body keys and the open link `flove://open/{target}` (plus `/{subject id}` where the type has a subject).
- Payloads carry **keys and arguments**, not finished text, because the receiving phone renders the notification in its own language (`title_key = "notif_question_answered"`, `body_args = {"name": "Deniz"}`).
- Delivery: the outbox trigger calls the `send-push` Edge Function through `pg_net` (`net.http_post`) right away; a `pg_cron` job every minute retries `pending`/`failed` rows with backoff (1, 2, 5, 15, 60 minutes, then give up) and resets `sending` rows older than 5 minutes.
- The project URL and a shared hook secret come from Supabase Vault (`vault.decrypted_secrets` names `project_url`, `push_hook_secret`). Burak adds them once (setup doc); migrations never contain them.
- `feed_events` rows older than 400 days and outbox rows older than 30 days are deleted by a nightly job.

### 4.5 Rituals (M09)

```
moods               id, couple_id, user_id, mood text (12 values), note text null (280), cleared_at null, created_at
day_ratings         id, couple_id, user_id, day date, rating int (1..5), line text null (280), mood text null (always null since the 2026-12-19 review), created_at
                    -- unique (couple_id, user_id, day)
appreciations       id, couple_id, from_user, to_user, body (1..280), hearted_at null, created_at
nudges              id, couple_id, from_user, created_at
```

- Mood values: `happy, sad, stressed, tired, excited, calm, anxious, loved, miss_you, cant_sleep, bad_day, need_boost`.
- **Feelings** (Share your feeling, any time of day, review 2026-12-19, D-105 to D-108): `set_mood(mood, note)` shares a feeling (locks the couple row, emits `mood_set` with `{mood}`, pushes "Deniz is feeling tired"; triggers mood-based letters, M12). A feeling is **active** until the earlier of 12 hours after it was shared and the start of the next couple day (`private.active_feeling`). `feelings_state()` returns `{mine, partner}`, each `{mood, created_at, expires_at}` or null. `clear_mood()` ends my active feelings at once (silent `mood_cleared` event: not in the feed, no push). `ask_feeling()` emits `feeling_asked` (push "Deniz wants to know how you're feeling", opens the feeling sheet); at most once an hour per sender (`LIMIT_REACHED:ask_pace`).
- `rate_day(rating, line, mood)`: day = `couple_today`; one per user per day (upsert until partner rated, then locked). Emits `day_rated`; when both rated, `ritual_completed`. The `p_mood` argument is kept for old app versions and ignored: Rate the day has no mood. `tonight_state()` returns no moods.
- Reveal rule on `day_ratings`: own row, or partner's row for a day the caller also rated.
- `send_appreciation(body)`: free limit 5 per couple day per user (`LIMIT_REACHED:appreciations`), premium unlimited. Emits `appreciation_sent`. `heart_appreciation(id)` emits `appreciation_hearted`.
- `send_nudge()`: limit 20 per day, minimum 30 seconds apart. Emits `nudge_sent` (push with vibration, refreshes the partner's widget).

### 4.6 Streak (M10)

```
couple_activity     couple_id, day date, user_id, kinds text[]   -- pk (couple_id, day, user_id)
couple_streaks      couple_id pk, run_start date null, milestone_run_start date null, current int, longest int, last_day date null, freezes_left int (0..2),
                    freeze_week text (ISO week of the last refill), milestone int (last milestone reached this run), updated_at
streak_days         couple_id, day date, status ('done','frozen','missed')   -- pk (couple_id, day), for the week strip
```

- A day **counts** when **both** partners did at least one core action that couple day: answered ≥ 1 daily question or rated the day. Game turns join in M14. The answer and rating triggers upsert `couple_activity` and call `private.note_activity`, which settles the day as soon as both have acted.
- A day that is not done when the couple day has ended (only one partner acted, or neither) is **frozen** when it follows a running streak and a freeze is left: the freeze is spent and the streak goes on. Otherwise it is **missed** and the streak resets to 0.
- Freezes per ISO week: 1 for free couples, 2 for premium (`07-premium.md`). The week's allowance is refilled when the first day of a new ISO week is settled (`freeze_week`).
- A late answer or rating on a day that was already settled reopens that day: it counts when both have acted and a frozen day gives its freeze back.
- `current` is `day - run_start + 1` (the run is stored, `streak_days` is kept whole, D-121); a milestone belongs to the run it was announced for (D-122). A `pg_cron` job every 15 minutes (`streak-close-days`) settles finished couple days, only for couples that have an open day, each in its own sub-transaction (D-123). It emits `streak_milestone` (payload `{days}`) when `current` first reaches 7, 30, 100 or 365 in a run; each milestone fires once per run. It emits `streak_freeze_used` (payload `{day}`) for every frozen day (feed only, no push).
- `streak_state()` returns the current streak, the longest run, the freezes left and max, the last seven couple days (status null while open) and today's progress (`me_done`, `partner_done`, `done`) for the Us tab and Home.
- `couple_stats()` returns all-time counts for the couple: questions revealed, answers compared and matched, days rated together, notes in the jar. It is not limited to the week.
- No points, no weekly competition.

### 4.7 Memories (M11)

```
memories            id, couple_id, created_by, title (1..80), happened_on date, place_name text null,
                    lat double null, lng double null, cover_photo_id uuid null, created_at, updated_at
memory_photos       id, memory_id, couple_id, path text, width int, height int, position int, created_at
memory_sides        memory_id, user_id, body (1..2000), updated_at   -- pk (memory_id, user_id)
```

- Both partners can read everything; only the creator can edit title/date/place/photos or delete the memory; each partner edits only their own side.
- Photo limits: free 10 per memory, premium 30.
- `on_this_day()` returns memories whose `happened_on` month/day equals today's (couple day), from earlier years.
- Storage policy on `storage.objects` for bucket `couple-media`: read/write only when `(storage.foldername(name))[1]::uuid = private.my_couple_id()`; delete only by the uploader (`owner = auth.uid()`).
- Events: `memory_created`, `memory_side_added`, `memory_photo_added`.

### 4.8 Letters (M12)

```
letters             id, couple_id, from_user, to_user, title (1..80), occasion text
                    ('date','feel_sad','miss_me','cant_sleep','anniversary','anytime'),
                    trigger_kind ('date','mood','anytime'), open_at timestamptz null, trigger_moods text[],
                    status ('draft','sealed','delivered','opened'), sealed_at, delivered_at, opened_at,
                    created_at, updated_at
letter_bodies       letter_id pk, body (1..5000), photo_path text null   -- the sealed content
```

- Migration `20261231110000_letters.sql` (D-154 to D-160). Names differ from the first draft of this table: `trigger_kind` (not `trigger`) and `trigger_moods` (a list, because `feel_sad` waits for `sad` or `bad_day`). The photo path is on `letter_bodies`, not `letters`, so the receiver cannot learn that a sealed letter has a photo.
- The **body and the photo live in `letter_bodies`**. Policy: the sender can always read them; the receiver only when the letter's status is `delivered` or `opened`. Drafts are visible to the sender only. The receiver sees sealed letters' titles, occasion and countdown, never the body.
- The photo object `{couple}/letters/{uuid}.webp` is readable from storage by the sender, and by the receiver once delivered. The storage select policy for `couple-media` carves out that folder; other folders keep the couple rule.
- `create_letter_draft(occasion, title, body, open_at)` and `update_letter_draft(id, title, body, open_at, photo_path)` write a draft. Date letters (`date`, `anniversary`) need a future `open_at`. `seal_letter(id)`: free tier allows 3 letters in `sealed` state per sender and no photo; premium unlimited and photo. `anytime` letters are delivered at sealing and do not count as waiting. Emits `letter_sealed` (not for `anytime`) or `letter_delivered`.
- Delivery: `deliver-letters` (`pg_cron` every 5 minutes) delivers due `date` letters; a trigger on `moods` delivers the **oldest** sealed `mood` letter whose `trigger_moods` contain the receiver's new mood (one per share). `open_letter` delivers a due date letter itself, silently, when the job has not run yet. Delivery emits `letter_delivered` with the sender as actor, so the receiver is pushed and the sender sees it only with "Include mine".
- `open_letter(id)` → `opened` (once; later calls change nothing), emits `letter_opened` (feed only). Only the receiver; `CONFLICT` before delivery.
- `letter_list()` returns the couple's letters without drafts that the caller did not write, newest first, at most 500, without bodies.
- Threads: `thread_messages` with `subject_type = 'letter'` are readable and writable by both partners once the letter is delivered or opened (`can_read_thread`).

### 4.9 Calendar (M13)

Migration `20261231120000_calendar.sql` (decisions D-178 to D-186). Writes go through functions; the tables are select-only for members.

```
events              id, couple_id, created_by (null for automatic events), title (1..80), notes text null (1..1000),
                    starts_at timestamptz, ends_at timestamptz null (not before starts_at), all_day bool,
                    kind ('date','plan','trip','birthday','anniversary','other'), together bool (counts for "next time
                    together"), recurrence ('none','weekly','monthly','yearly'), who ('me','partner','both', seen from the
                    creator), reminders int[] (minutes before: 0, 10, 30, 60, 120, 1440; all-day: -540, 900), armed_at, auto bool,
                    auto_key text null (unique per couple: 'birthday:<user id>' or 'anniversary'), person_id (the
                    birthday's person), hidden bool, created_at, updated_at
event_responses     event_id, couple_id, user_id, status ('yes','no','maybe'), updated_at   -- pk (event_id, user_id)
event_reminders_sent event_id, occurrence date, minutes int, sent_at   -- pk (event_id, occurrence, minutes); no API access
```

Functions (all `FLOVE:CODE` errors): `create_event`, `update_event` (creator only; replaces every field, D-186), `delete_event` (creator only), `set_event_hidden` (automatic events only, D-183), `respond_event(id, yes|maybe|no)` (attendees only, not automatic events), `set_birthday(date)` (1900 to tomorrow, `FLOVE:INVALID:birthday`), `events_between(from, to)` (non-hidden occurrences, at most 800 days), `next_together()`, `event_list()` (the couple's events with the answers, for the app's copy and the Needs you rule).

- **Automatic events** (D-178): a birthday (yearly, `person_id`, `who = both`) for each partner with a birthday, and the anniversary (yearly from `couples.together_since`). Triggers on `couple_members`, `couples.together_since` and `profiles.birthday` call `private.sync_auto_events`, which updates the row in place and never duplicates it; a cleared birthday deletes its row. A hidden automatic event stays hidden across re-syncs. Feb 29 falls on Feb 28 in other years.
- **Recurrence** (D-179): `private.event_occurrences` expands weekly, monthly and yearly events in the couple's time zone and keeps the local time of day. Monthly events on the 29th to 31st fall on the last day of a shorter month.
- **Reminders** (D-180): the `event-reminders` job runs every 5 minutes. An occurrence is due for an offset when `start - offset <= now < start + 5 min`; `event_reminders_sent` makes each reminder fire once. The outbox rows go to the attendees (kind `event_reminder`, switch `event_reminder`).
- **Feed** (D-181, D-182): `event_created` and `event_updated` (payload `{title}`, plus `just_me` for a "Just me" event) are pushed to the attendees, and a new "Just me" event to the partner too (D-206); `event_response` (payload `{title, status}`) is a feed row without a push; `event_changed` (delete, hide, birthday or anniversary change) is a silent feed row that is not pushed and not shown, so the partner's app refetches the calendar.
- `next_together()` returns the next occurrence, not yet over (without an end: not yet started, D-209), of an event with `together = true` that neither partner said No to (automatic events are not "together").
- **Review fixes** (`20261231120200_calendar_review_fixes.sql`, D-196 to D-205): a person's event is `together` exactly when `who = 'both'`; all-day reminders count from local midnight and are due for three hours; none is sent whose time had passed at `armed_at`; moving an event re-arms reminders and removes the partner's answer; automatic events remind the day before; a changed couple time zone keeps all-day dates; `get_event` also returns the next occurrence.
- **Follow-up** (`20261231120300_calendar_followup.sql`, D-206, D-207): quiet hours set `quiet` instead of `silent` on reminders; the "Just me" rules above. Home's "Coming up" reads `events_between` once per refresh.

### 4.10 Explore (M14, M15)

```
games               id, key unique, mechanic ('know_me','open_up','closer','future_us','repair','quick_sparks','values'),
                    premium bool, minutes int, sort int, active bool
game_texts          game_id, locale, title, description
game_prompts        id, game_id, key, position, kind ('choice','scale','text','rank','consent')
game_prompt_texts   prompt_id, locale, prompt, options text[] null
game_sessions       id, couple_id, game_id, started_by, status ('active','results','abandoned'), created_at, updated_at
game_responses      session_id, prompt_id, user_id, value jsonb, created_at   -- pk (session_id, prompt_id, user_id)
game_turns          session_id, user_id, finished_at null   -- pk
checkins            id, couple_id, week text (ISO week), started_by, created_at   -- unique (couple_id, week)
checkin_answers     checkin_id, user_id, question_key, value jsonb
date_ideas          id, key, premium, tags   + date_idea_texts(locale, title, description)
date_idea_votes     couple_id, idea_id, user_id, vote ('yes','no','maybe')
bucket_items        id, couple_id, created_by, title, done_at null, done_by null
love_language_results user_id, scores jsonb, primary_language text, created_at
```

- Game responses follow the reveal rule (partner rows visible after the caller finished their turn). `finish_turn(session)` emits `game_turn` and, when both finished, computes results with `private.game_results(session)` per mechanic and emits `game_finished`.
- Results per mechanic (ported from the old `exploreGamesV2/results.ts`): `know_me` counts matches of guesses, `quick_sparks` shows agreement per prompt, `closer` only reveals items **both** consented to, `future_us` and `values` compare rankings (top-3 overlap), `open_up` and `repair` show both answers side by side.
- Date ideas: `matches` view returns ideas where both voted `yes`.

### 4.11 Location (M19)

See `06-location.md`.

```
location_consent    couple_id, user_id, consented bool, mode ('live','on_my_way'), paused bool, updated_at   -- pk
live_locations      user_id pk, couple_id, lat, lng, accuracy_m, battery int null, updated_at, expires_at null
places              id, couple_id, created_by, name (1..40), lat, lng, radius_m (100..1000), notify ('both','me','partner'), created_at
place_events        id, couple_id, user_id, place_id, kind ('arrive','leave'), created_at
```

- `live_locations` keeps only the latest point per user (no history). A partner's row is readable only when: both `consented`, neither `paused`, the row is not expired, and `is_premium(couple)`.
- Max 5 places per couple. `report_place_event(place_id, kind)` emits `place_arrive`/`place_leave` for the partner (only if both consented).
- A nightly job deletes expired `live_locations` and `place_events` older than 30 days.

### 4.12 Account (M16)

- `delete-account` Edge Function (authenticated): unpairs if needed, deletes the user's storage objects, rows authored by the user that are not shared history, then `auth.admin.deleteUser`. Shared rows (memories created by the partner, the partner's answers) stay with the partner's data until the couple is ended; an ended couple with no remaining members is deleted by a nightly job together with its storage folder.
- `export-data` Edge Function: builds a JSON file (profile, couple, answers, ratings, memories with sides, letters sent and opened, events) plus a list of signed photo URLs valid 7 days, stores it at `{couple_id}/exports/{user_id}-{timestamp}.json`, returns a signed URL. The app offers to share or save it.

## 5. Realtime

- Enable the Realtime publication for: `feed_events`, `thread_messages`, `couples`, `live_locations`.
- Clients subscribe with filters (`couple_id=eq.<id>`); RLS decides what each client receives.

## 6. Edge Functions

| Function | Auth | Secrets | Purpose |
|---|---|---|---|
| `send-push` | Shared hook secret header (called by Postgres) | `FCM_SERVICE_ACCOUNT` (JSON) | Claims outbox rows, sends FCM HTTP v1 messages per token, deletes tokens FCM reports as unregistered (only that token), records the result. |
| `delete-account` | User JWT | service role (built in) | Account deletion cascade. |
| `export-data` | User JWT | service role | Data export. |
| `spotify-search` | User JWT | `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` | Optional M20. |
| `play-billing` | User JWT + Pub/Sub push | `PLAY_SERVICE_ACCOUNT` | M23 purchase verification and real-time notifications. |

Functions are TypeScript for Deno, use `npm:`/`jsr:` imports pinned to exact versions, and have unit tests run with `deno test` in CI where practical.

## 7. Scheduled jobs (`pg_cron`, defined in migrations)

| Job | Every | Milestone |
|---|---|---|
| `push-retry` | 1 min | M07 |
| `daily-sets-and-new-day-push` (create today's set and send "new questions" at the couple's day start) | 15 min | M07 (after push exists) |
| `streak-close-days` | 15 min | M10 |
| `deliver-letters` | 5 min | M12 |
| `event-reminders` | 5 min | M13 |
| `ritual-reminder` (per user `ritual_reminder` time, skip if already rated) | 15 min | M09 |
| `cleanup` (expired invites, old outbox, old feed, expired locations, ended couples) | daily 03:00 UTC | M07, extended later |

## 8. Testing the backend

- `supabase/tests/database/*.test.sql` with pgTAP. Each feature milestone adds tests for: RLS (member vs non-member vs partner before/after reveal), every RPC's happy path and each error code, limits, and triggers that emit feed events.
- Test users are created inside tests with a small helper (`tests.create_user(email)` + `tests.authenticate_as(user)` that sets `request.jwt.claims` and `role authenticated`), defined in the first test migration file under `supabase/tests/database/000_helpers.test.sql` (or `supabase/seed.sql` for local only).
- CI runs `supabase start`, `supabase db reset` and `supabase test db` (Docker on the runner). The Claude Code cloud sandbox has Docker too, so Claude runs the same commands locally before pushing.
- `supabase db lint --level error` must pass.
