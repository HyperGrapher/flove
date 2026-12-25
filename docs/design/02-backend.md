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
│  ├─ music/              song links, search, matches, the Spotify account (M21A, M21C, M21F)
│  └─ play-billing/       (M24)
├─ tests/database/        pgTAP tests (*.test.sql), run with `supabase test db`
└─ seed.sql               local-only seed (fake users, sample content) for tests and local runs
```

## 1. Environments

| Project | Used by | When |
|---|---|---|
| `flove-dev` (Supabase free tier) | Every PR build and every `master` build until M23 | Now |
| `flove-prod` | Play Store builds | Created in M23 |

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
- `unpair()` sets `left_at` on both members, `couples.status = 'ended'`, emits nothing to the partner feed but sends a push. Data stays readable to **neither** user through the app after unpair, except that the data export holds what each one wrote there (§4.12, D-286). (Simple rule for v1: after unpair, an ended couple is invisible; data export is offered before confirming.)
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
thread_messages     id, couple_id, subject_type ('question','ritual','game','letter','memory'), subject_id uuid (for 'game': a game_round_prompts id),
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

- `silent` on `feed_events` only means "not listed in the feed". A trigger on `feed_events` insert creates one outbox row for each partner who is not the actor when the type pushes (the Push column in `05-feed.md`, kept as the `private.push_types` table), unless the type is turned off in their prefs (then the row is `skipped`). Prefs are a `jsonb` map of push type to boolean; a missing key means on. The app writes only through `register_push_token`, `unregister_push_token`, `set_notification_prefs`, `get_notification_prefs`, `send_test_push` and `set_push_token_widgets`.
- M07 push types (`private.push_types`): `paired`, `question_answered`, `questions_completed`, `thread_message`, `new_day`, `premium_changed`. Each row names its title and body keys and the open link `flove://open/{target}` (plus `/{subject id}` where the type has a subject).
- Payloads carry **keys and arguments**, not finished text, because the receiving phone renders the notification in its own language (`title_key = "notif_question_answered"`, `body_args = {"name": "Deniz"}`).
- Delivery: the outbox trigger calls the `send-push` Edge Function through `pg_net` (`net.http_post`) right away; a `pg_cron` job every minute retries `pending`/`failed` rows with backoff (1, 2, 5, 15, 60 minutes, then give up) and resets `sending` rows older than 5 minutes.
- The project URL and a shared hook secret come from Supabase Vault (`vault.decrypted_secrets` names `project_url`, `push_hook_secret`). Burak adds them once (setup doc); migrations never contain them.
- Widgets (M18): a second trigger on `feed_events` enqueues one silent row of kind `refresh` when an event changes a widget and no push of its own goes out (D-308), and only to a partner with a token whose `widgets` flag is on (D-315, `push_tokens.widgets`).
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

- A day **counts** when **both** partners did at least one core action that couple day: answered ≥ 1 daily question or rated the day. A finished game turn counts too (from M14). The answer and rating triggers upsert `couple_activity` and call `private.note_activity`, which settles the day as soon as both have acted.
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

### 4.10 Explore and games (M14, M15, M16)

How the games behave is in `13-explore-games.md`; the content format in `12-content.md` §3. This section is the data. Writes go through functions; tables are select-only for members unless said otherwise.

**Catalog** (content; readable by every signed-in user, written only by content migrations and, later, the admin panel):

```
game_types            key text pk ('know_me','this_or_that','most_likely','deep_talk','same_page','wish_list','grow_together'),
                      sort int, round_size int, round_min int, round_max int, live_ok bool, active bool
game_decks            id uuid pk, key text unique (stable forever), type_key fk, premium bool, sort int,
                      flow ('standard','checkup') default 'standard' (checkup only for grow_together), art_key text null,
                      stage_tags text[] default '{}', active bool, origin ('seed','admin'), seed_hash text null,
                      admin_edited_at timestamptz null, title (1..40), description (1..140), created_at, updated_at
game_prompts          id uuid pk, deck_id fk, key text unique (stable forever), kind ('choice','scale','who','text','rank',
                      'consent','area_rating'), depth smallint 1..3, area text, area2 text null, tone text, measure text,
                      sensitivity ('normal','sensitive','consent'), guess_safe bool, stage_tags text[], ai_eligible bool, special text null,
                      active bool, rev int (current revision), origin ('seed','admin'), seed_hash text null,
                      admin_edited_at timestamptz null, created_at, updated_at
game_prompt_revisions prompt_id, rev int, kind, depth, area, area2, tone, measure, ai_eligible,
                      body jsonb, created_at   -- pk (prompt_id, rev); insert-only (a trigger rejects update and delete)
```

- `body` is English (D-G13): `{"self": "...", "guess": "...", "hint": "...", "low": "...", "high": "...", "options": [{"key": "coffee", "label": "...", "icon": "coffee"}]}`. Option keys never change meaning; `icon` is optional and from `content/games/option-icons.txt` (D-211). `guess` only for Know Me, `low`/`high` only for sliders. Deck titles and descriptions are English too. Machine translation comes later as a cache per revision (`12-content.md` §3.4); nothing for it is built in M14 to M16.
- **Snapshots, not copies:** a round stores `(prompt_id, rev)` for each drawn prompt. Editing a prompt's text, options, depth or tags (seed or admin) inserts a new revision and bumps `game_prompts.rev`; old revisions never change, so every answered prompt keeps showing exactly what was asked. A prompt's `kind` and its option keys can't change once any revision was drawn: that needs a new prompt (`private.revise_prompt` raises `FLOVE:INVALID:prompt_kind`). Retiring = `active = false` (never delete).
- **Seed vs admin:** content migrations (`12-content.md` §4) upsert through `private.seed_game_deck(...)` and `private.seed_game_prompt(...)`: insert when the key is new; when it exists, `origin = 'seed'` and `admin_edited_at is null`, and the YAML hash changed, update and add a revision; otherwise (edited in the admin panel) leave it. The admin panel (later milestone) sets `admin_edited_at` on every edit and uses the same `private.revise_prompt`.
- **No cap on prompts:** decks grow weekly. Counts are always computed (`count(*)` of active prompts), never stored.

**Play** (per couple; RLS members only):

```
game_prefs            user_id pk, comfort smallint 1..3 default 2, insights_consent_at timestamptz null (unused until
                      insights), updated_at   -- own row only; the partner never reads it
game_rounds           id uuid pk, couple_id, deck_id, type_key, mode ('async','live'), status ('active','complete','ended'),
                      depth_cap smallint, size smallint, premium_at_finish bool null, started_by, created_at,
                      completed_at null, ended_at null, ended_by null
                      -- unique (couple_id, deck_id) where status = 'active'
game_round_players    round_id, user_id, finished_at null, revealed_at null, last_nudged_at null   -- pk (round_id, user_id)
game_round_prompts    id uuid pk, round_id, position smallint, prompt_id, rev int   -- unique (round_id, position), (round_id, prompt_id)
game_answers          round_prompt_id, user_id, role ('self','guess'), value jsonb null, passed bool, locale text,
                      private_insights bool default false, answered_at, deleted_at null
                      -- pk (round_prompt_id, user_id, role)
game_reactions        round_prompt_id, user_id, reaction ('love','laugh','wow','proud'), created_at   -- pk (round_prompt_id, user_id)
game_results          round_id pk, summary jsonb, rules_version int, computed_at
game_seen             couple_id, prompt_id, round_id, seen_at   -- pk (couple_id, prompt_id)
game_growth           round_id, user_id, focus_area text (the prompt's key), wish text (1..200), created_at   -- pk (round_id, user_id); M15
game_experiments      id, couple_id, round_id, area text, title text (1..200), from_user_id, starts_on date, ends_on date,
                      status ('active','tried','not_tried','changed'), status_by null, updated_at, created_at   -- M15
game_couple_prefs     couple_id pk, pause_word text null (1..30), pause_word_set_by, updated_at   -- M15, set from Repair Kit results
```

- `value` by kind: `choice` `{"option":"key"}`, `scale` `{"n":1..5}`, `who` `{"who":"me"|"partner"|"both"}` (answerer's view), `text` `{"text":"1..500"}`, `rank` `{"top":["k1","k2","k3"]}`, `consent` `{"consent":"yes"|"maybe"|"no"}`, `area_rating` `{"n":1..4}` (1 Thriving … 4 Wish we had more). A pass has `passed = true` and no value. Know Me prompts have a `self` and a `guess` row per person; all other kinds only `self`.
- **Reveal rule** (RLS via `private.game_answer_visible`): my rows always; a partner row when (a) the round is `complete`, or (b) the round is `live` or the type is `deep_talk` and **both** of us have answered (or passed) the same round prompt in every role (D-212); and **never** for kinds `consent` and `area_rating`. Deleted answers have no value (`delete_my_answer` clears it).
- `private_insights` of the partner's answers is never returned. `game_round_prompts.seen_before` remembers whether a card was a repeat, and `game_prompts.sort` keeps the order of the YAML.
- **Realtime:** next to the visible events, a silent `game_changed` (payload `round_id`, no feed row, no push) makes the other phone fetch the round again. `game_reaction` writes at most one visible row per round in 30 minutes (D-213).
- `game_growth` rows become readable to the partner once both finished. `game_results` readable by members once `complete`.

**Functions** (all `FLOVE:CODE` errors; the app never writes tables directly):

- `explore_state()`: open rounds with both progress counts and whose turn, rounds ready for my reveal, per deck `total` (active prompts), `seen`, `fresh` (unseen within the shared cap), `new_since_last` (added after the couple's last round in that deck), the shared comfort level (not the partner's), premium state, whether a free check-up is available this month, story counts, last three rounds.
- `deck_prompts(deck_key)`: the deck sheet list: seen prompts with text, up to three unseen teasers, the remaining count.
- `set_game_comfort(level)`.
- `start_round(deck_key, mode)`: returns the open round of that deck, else creates one: checks premium (`FLOVE:PREMIUM_REQUIRED`), the monthly free check-up (`FLOVE:LIMIT:grow_monthly`), `live` only for `live_ok` types, sets `depth_cap`, calls `private.draw_round` (`13-explore-games.md` §7.6; `FLOVE:DECK_EMPTY` below 4 eligible prompts), marks drawn prompts seen.
- `get_round(round_id)`: round, players' progress, prompts with their revision body (English), the caller's answers, the partner answers the reveal rule allows, reactions, results when complete.
- `answer(round_prompt_id, role, value)` and `pass_prompt(round_prompt_id, role)`: validate value against the revision's kind and option keys; allowed until the caller finished (Deep Talk and live: until the partner answered that prompt).
- `finish_turn(round_id)`: every prompt answered or passed in every role; emits `game_turn` to the partner, or, when both finished, sets `complete`, `premium_at_finish`, stores `private.game_results(round)` and emits `game_finished`. Counts as a core action for the streak (`private.note_activity`).
- `mark_revealed(round_id)`, `react(round_prompt_id, reaction or null)` (emits `game_reaction`, grouped, no push; like thread messages, refused on rating cards and on wishes not both said yes to), `nudge_round(round_id)` (only after my own turn is finished and before the partner's, else `FLOVE:INVALID:turn`; once per round per day, `FLOVE:LIMIT:nudge`; emits `game_nudge`), `end_round(round_id)` (unmarks unanswered prompts as seen).
- `delete_my_answer(round_prompt_id, role)` (clears the value, sets `deleted_at`, recomputes results) and `set_answer_private(round_prompt_id, role, bool)`.
- `game_history(before, limit)`: finished rounds with their result line; for free couples only the last 10 plus rounds with `premium_at_finish` (`07-premium.md`).
- M15: `set_growth(round_id, focus_area, wish)` (check-up flow, before `finish_turn`), `start_experiment(round_id, from_user_id)`, `set_experiment_status(id, status)`, `set_pause_word(text)`, a check-up can only be finished with `set_growth` (`FLOVE:INVALID:growth`), and `get_round` returns `growth`, `experiment` and `pause_word`, with `key` on every prompt; `learned_summary()` (love map per area, things learned, strengths, wishes, current experiment).

**Results** (`private.game_results`, deterministic from answers and revisions, so recomputing after a deleted answer is safe; `rules_version` = 1):

- `know_me`: per guess `in_sync` (same option; scale within 1) or `new`; totals, the list of new things (prompt id, whose answer, option key or scale), per-area in-sync counts.
- `this_or_that`: per prompt same or `debate`; totals.
- `most_likely`: answers normalised to people; agree / both said me / differ; totals.
- `deep_talk`: no score; per prompt both answered; count of threads.
- `same_page`: sliders aligned when within 1 step; rank shared picks; the one biggest gap (largest slider distance, then fewest shared picks).
- `wish_list`: **only** the keys both said `yes` to. Nothing else about consent answers is stored in the summary.
- `grow_together`: check-up: strength areas (both rated 1 or 2), both focus areas and wishes, whether the focus areas match, a `gentle` flag when both rated most areas 3 or 4. Ratings themselves are not in the summary. Talk decks: like `same_page`.

**Explore extras (M16):** migrations `…170000_explore_extras.sql`, `…170100_dev_extras.sql`, `…170200_content_v4.sql`, and the review's `…180000_explore_extras_review_m16.sql` and `…180100_dev_extras_review_m16.sql`.

```
explore_content       the check-in questions, the seven ways and the repair steps of the content pipeline, English (D-G13)
checkins              id, couple_id, week text (ISO week), started_by, created_at   -- unique (couple_id, week)
checkin_players       checkin_id, user_id, done_at, seen_at
checkin_cards         id, checkin_id, question copied at the start   -- the subject of threads and reactions (D-242)
checkin_answers       checkin_id, user_id, question_key, value jsonb
checkin_reactions     one reaction per person and card
date_ideas            id, key, premium, tags, title, description, ...
date_idea_votes       couple_id, idea_id, user_id, vote ('yes','no','maybe')
bucket_items          id, couple_id, created_by, title, source ('manual','wish_list','same_page','date_idea'), source_key null,
                      done_at null, done_by null
cup_results           id, couple_id, user_id, scores jsonb (seven ways, 0..5 each), top3 text[], created_at   -- history of snapshots
```

- `extras_state()` returns everything the five screens and Explore need except the idea deck: this week's and last week's check-in, `late_checkin` (last week's that one of us can still finish, with `late_until`), cups, ways, steps, bucket, matches, planned things, pause word. It is separate from `explore_state()`.
- Check-in: `start_or_get_checkin()`, `answer_checkin(id, answers, finish)`, `get_checkin(id)`. Answers open once both finished. With an experiment that runs when it is made, it adds "Did we try our experiment?"; the status changes once both finished (D-243). `extend_experiment(id, checkin_id)` only from the newest check-in that asked.
- Date ideas: `next_date_ideas(filter, limit)`, `vote_date_idea(id, vote)`, `date_idea_matches()`. Only ideas both voted `yes` on ever reach the partner.
- What fills your cup replaces the love languages quiz (D-G05): `save_cup_result(scores)`, `cup_latest()`. Only results of the current couple count. The partner sees the latest result only, and only after taking their own (D-244); `profiles.love_language` stays unused (null).
- Bucket list: `add_bucket_item(title, source, source_key)`, `toggle_bucket_item`, `delete_bucket_item` (own only). The title of a shared wish or idea is taken from the server, and the same one added twice is one item (D-245).

### 4.11 Location (M20)

See `06-location.md`.

```
location_consent    couple_id, user_id, consented bool, mode ('always','live','on_my_way'), mode_after, paused bool, trip start and end, trip_near, places_closed_at, asked_at, updated_at   -- pk
live_locations      user_id pk, couple_id, lat, lng, accuracy_m, battery int null, updated_at, expires_at
places              id, couple_id, created_by, name (1..40), icon, lat, lng, radius_m (100..1000), for_user (always the partner of created_by), active, closed_at, created_at
place_events        id, couple_id, user_id, place_id, kind ('arrive','leave'), created_at
```

- `live_locations` keeps only the latest point per user (no history). A partner's row is readable only when: both `consented`, neither `paused`, the row is not expired, and `is_premium(couple)`.
- Max 5 places per person. RLS shows a place only to its maker; the partner's phone gets `watch` (id, lat, lng, radius) from `location_state()`. `report_place_event(place_id, kind)` runs on the phone the place is about and writes `place_arrive`/`place_leave` with `only_for` = the maker (only if both consented).
- `feed_events.only_for` (null: both of us) hides a row from the other one, in RLS, realtime and pushes (D-327).
- `location_state()` is the one read: both sides, the places and the partner's position when it may be seen. The app never reads the tables.
- `set_location_consent(consented, mode)`, `ask_location_consent()` (every 12 h, D-271), `pause_location(paused)`, `report_location(...)` (false when nobody may see it), `start_on_my_way()` / `stop_on_my_way()` (8 h), `create_place`, `update_place`, `delete_place`, `report_place_event(place_id, kind, at)`.
- A trip sets `mode` to `on_my_way` and keeps the old one in `mode_after`; the trigger `location_consent_closed` puts it back however the trip ends. A start emits `trip_started` (D-328). After each report of a trip `private.trip_progress` emits `trip_near` (once, within 1 km) or ends the trip with `trip_arrived` (D-321, D-322). Positions of `always` and `live` expire after 7 days, a trip's with the trip when nothing else is shared.
- `private.location_fresh`: a position of the last 10 minutes. Only then does `start_on_my_way` find us "together", and only then may a trip that was never apart end (D-332). One `trip_started` push per 10 minutes; a start within that time is a silent `location_changed`.
- `private.places_closed_at(couple)`: arrivals before the last pause, no or end of premium no longer count for `at_place` and for "the same thing twice" (D-334). `update_place` keeps the stored point when the new one is within 5 m.
- `memories.lat` / `lng` are set and cleared by the memory functions; both or neither. A new or moved spot needs premium (`PREMIUM_REQUIRED`); one from before stays and can be taken off (D-329).
- `app_config.places_enabled` (`false`) switches the places off for everyone without an app update; live sharing goes on.
- `location-cleanup` (every 15 min) deletes expired `live_locations` and `place_events` older than 30 days.

### 4.12 Account (M17)

- `update_couple_settings(p_day_start, p_together_since, p_timezone)` changes what either partner may change and returns the couple. A day start is from 00:00 to 11:59 (`FLOVE:INVALID:day_start`, D-285). A new day start or time zone waits in `pending_*` columns until the next day starts, so the running day never repeats or gets skipped (D-254). It writes the feed event `couple_settings_changed`.
- `hidden_events()` lists the hidden birthdays and anniversary with their first day.
- `unpair()` tells the partner with the push `unpaired`; in their quiet hours it is shown quietly, never dropped (D-287). A changed name or photo sends a silent `profile_changed`.
- `delete-account` Edge Function: needs a sign-in of the last 10 minutes, read from the token (`FLOVE:REAUTH_REQUIRED`, D-256). It unpairs, deletes the user's own files and rows, then `auth.admin.deleteUser`. A couple that nobody belongs to any more is deleted together with its storage folder, at once or by the nightly purge (D-257).
- `export-data` Edge Function: builds a JSON file (profile, couple, answers, ratings, memories with sides, letters written or opened, events, the caller's own game answers with the prompt texts shown and the shared round results; never the partner's `consent` or `area_rating` answers) with photo links valid 7 days. `export_my_data()` runs as the caller, so the row policies of the app also guard the file. It is stored in the private bucket `exports` at `{user_id}/{timestamp}.json`, which no client can read, and answered as a signed link. Files are deleted after 7 days (D-255). It also holds my own Grow Together wishes, event answers, reactions, sent nudges and game settings, and `earlier_couples`: for each couple I left, only what I wrote there (answers with the question, ratings, feelings, appreciations sent, my memories and my photos, my sides on the partner's memories with their title, my letters, messages, game and check-in answers and the list above; D-286). Asked again within 10 minutes, the last export's link is answered, unless the caller unpaired or paired since (`membership_stamp()`, D-288); the file is `{timestamp}-{stamp}.json`. M20 wraps the function (`private.export_my_data()` holds the part before it) and adds `location`, `places`, `my_place_events`, `memory_places` and `earlier_memory_places` (D-318).

### 4.13 Music (M21A to M21G)

Tables, functions, row policies and the reasons are in `14-music.md` §4, §6.3, §7 and §8. In short:

```
songs, song_reactions      the couple's songs; Today's song is the row with a day
moment_songs               Song of the moment: one row per person, no history
music_people               can this person's Spotify start a chosen song      M21B
music_tracks               title, artist, cover and length of a track, and the Spotify version of a YouTube song;
                           written by the Edge Function only
memories.song_id, letter_bodies.song_id, songs.letter_id, couples.our_song_id      M21C
guess_rounds, guess_secrets    Hum it and Guess the song; the title stays hidden until the guess      M21D, M21E
who_rounds, who_answers        Who sent it?      M21E
private.music_accounts         the Spotify account's switches; its token is in Vault      M21F
private.music_common           what both of us play, kept for a day      M21F
listen_sessions, listen_queue  Listen together      M21G
private.listen_people          which phone was there last, and whether its song is loaded      M21G
```

- A part is on when its key exists and `app_config` has no `music_<name>` = false (`private.music_on`).
- The Spotify account (M21F): the app calls `my_music_account()`, `set_music_sharing(p_now, p_taste, p_recent)` and `disconnect_music()`. The Edge Function `music` has the actions `connect`, `now`, `recent`, `common` and `playlist_create`; `music_access` tells it whose token it may use for what, and answers nobody for a switch that is off. `renew_music_token` replaces a token only if it is still the one that was used.
- Listen together (M21G): the app calls `invite_listen`, `join_listen`, `my_listen_session(p_here)`, `set_listen_state(p_action, p_position_ms, p_seq)`, `queue_listen`, `drop_listen`, `fill_listen` (more of Our songs), `keep_listened` (what we heard goes to Our songs), `leave_listen` and `server_time()`. Every one answers with the whole session. `seq` counts the changes, so two people who press Next at once skip one song, not two.
- Titles never go into a feed payload, a push or a log.
- Bucket `couple-audio` (M21D): private, `audio/mp4`, 1 MB, `{couple}/hums/{round_id}.m4a`. Every function that lists or deletes files of a person or couple has to know it.

## 5. Realtime

- Enable the Realtime publication for: `feed_events`, `thread_messages`, `couples`, `live_locations`.
- Games (M14): a private Realtime channel per couple, `games:<couple_id>`, for presence and `flip` broadcasts, authorised by an RLS policy on `realtime.messages` that allows members of that couple only (`13-explore-games.md` §8). No game table is in the publication; the app re-fetches `get_round` after a broadcast or a feed event.
- Listen together (M21G): the private channel `listen:<couple_id>` with the same kind of policy, for `again` ("read the session again") and hearts. Neither table is in the publication.
- Clients subscribe with filters (`couple_id=eq.<id>`); RLS decides what each client receives.

## 6. Edge Functions

| Function | Auth | Secrets | Purpose |
|---|---|---|---|
| `send-push` | Shared hook secret header (called by Postgres) | `FCM_SERVICE_ACCOUNT` (JSON) | Claims outbox rows, sends FCM HTTP v1 messages per token, deletes tokens FCM reports as unregistered (only that token), records the result. |
| `delete-account` | User JWT | service role (built in) | Account deletion cascade. |
| `export-data` | User JWT | service role | Data export. |
| `purge-files` | Shared hook secret header (called by Postgres) | service role | Nightly: old exports and the files of deleted couples. |
| `music` | User JWT; hook secret header for the job `music-playlists` | `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET`, `YOUTUBE_API_KEY` (each optional) | M21A: reads a shared song link and looks it up. M21C: search and matches. M21F: the Spotify account (`14-music.md` §4.4, §7). |
| `play-billing` | User JWT + Pub/Sub push | `PLAY_SERVICE_ACCOUNT` | M24 purchase verification and real-time notifications. |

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
| `location-cleanup` (expired positions, trips that are over, place events older than 30 days) | 15 min | M20 |
| `hum-cleanup` (recordings nobody saved) | daily | M21D |
| `music-playlists` (hands the playlists where something changed to `music`, 20 at a time) | 10 min | M21F |
| `cleanup` (expired invites, old outbox, old feed, ended couples) | daily 03:00 UTC | M07, extended later |

## 8. Testing the backend

- `supabase/tests/database/*.test.sql` with pgTAP. Each feature milestone adds tests for: RLS (member vs non-member vs partner before/after reveal), every RPC's happy path and each error code, limits, and triggers that emit feed events.
- Test users are created inside tests with a small helper (`tests.create_user(email)` + `tests.authenticate_as(user)` that sets `request.jwt.claims` and `role authenticated`), defined in the first test migration file under `supabase/tests/database/000_helpers.test.sql` (or `supabase/seed.sql` for local only).
- CI runs `supabase start`, `supabase db reset` and `supabase test db` (Docker on the runner). The Claude Code cloud sandbox has Docker too, so Claude runs the same commands locally before pushing.
- `supabase db lint --level error` must pass.
