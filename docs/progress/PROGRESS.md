# Progress

Claude Code updates this file in every milestone PR: the row's status, the PR link, and a short "Notes" section for the milestone (what's done, what's left, anything Burak should know). Burak's merge makes the row final.

Status values: `not started`, `in progress`, `in review` (PR ready, waiting for Burak's phone test), `done` (merged), `skipped`.

| # | Milestone | Status | PR | Notes |
|---|---|---|---|---|
| M00 | Project skeleton and CI | done | [#1](https://github.com/HyperGrapher/flove/pull/1) | Merged |
| M01 | Design system | done | [#2](https://github.com/HyperGrapher/flove/pull/2) | Merged |
| M02 | Supabase foundation | done | [#3](https://github.com/HyperGrapher/flove/pull/3) | Merged |
| M03 | Sign-in | done | [#4](https://github.com/HyperGrapher/flove/pull/4) | Merged |
| M04 | Onboarding and pairing | done | [#5](https://github.com/HyperGrapher/flove/pull/5) | Merged |
| M04A | Solo testing (Flove B, test partner bot) | done | [#7](https://github.com/HyperGrapher/flove/pull/7) | Merged |
| M05 | Daily questions | done | [#8](https://github.com/HyperGrapher/flove/pull/8) | Branch `m05-daily-questions` |
| M06 | Question bank and premium foundation | done | [#9](https://github.com/HyperGrapher/flove/pull/9) | Branch `m06-content-premium`. 625 questions (414 free, 211 premium) in YAML, `build_content.py` and tests, `set_test_premium`, `question_history`, premium UI, DevTools. Decisions D-57 to D-64. |
| M07 | Push notifications | done | [#12](https://github.com/HyperGrapher/flove/pull/12) | Branch `m07-push`. Backend (outbox, `send-push`, cron, pgTAP and Deno tests), data layer, `core:notifications` (FCM service, token registrar, channels, deep links), Home pre-prompt, notification settings, DevTools push rows. Decisions D-77 to D-79. Sandbox Maven Central mirror: see D-79 and the note under M07. |
| M08 | Partner feed | done | [#15](https://github.com/HyperGrapher/flove/pull/15) | Branch `m08-feed`. Feed screen with chips, Needs-you rules, filter sheet with saved filters, date pill, New activity pill, tab badge, row navigation, read marks (Room + `mark_feed_read` RPCs), Test partner `respond_pending`. Decisions D-83 to D-85. Paging with RemoteMediator and server read sync are in the follow-up PR (D-85). |
| M09 | Tonight ritual, appreciations, nudges | done | [#17](https://github.com/HyperGrapher/flove/pull/17) | Merged 2026-12-20. |
| M10 | Streak and Us tab | done | [#20](https://github.com/HyperGrapher/flove/pull/20) | Merged 2026-12-20. | Branch `m10-streak-us`. Shared streak with weekly freezes and milestones (migration `20261229100000_streak_us.sql`, 15-minute close job, `streak_state()`, `couple_stats()`), Us tab with streak card, week strip and space tiles, Jar of appreciations, Home streak pill and heart burst, feed rows and the `streak_milestone` push. Decisions D-109 to D-120. pgTAP runs in CI (Docker isn't available locally, D-120). |
| M11 | Memories | done | [#22](https://github.com/HyperGrapher/flove/pull/22) | Merged 2026-12-21. | Branch `m11-memories`. Memories tab (timeline and grid, On this day), memory detail with both sides, editor with photos (free 10, premium 30), full-screen viewer, Home On this day card, Reveal "Save as memory", feed rows, Settings switches and pushes for memories, Test partner memory actions. Photo uploads are WorkManager jobs that survive closing the app and network drops. Migration `20261231100000_memories.sql`, Room v8, decisions D-127 to D-142. pgTAP runs in CI. |
| M12 | Open When letters | done | [#24](https://github.com/HyperGrapher/flove/pull/24) | Branch `m12-letters`. Letters backend (migrations 20261231110000 and 20261231110100), letters model, push and feed types, Room v9, the feature/letters module (list, Writer, letter view), the Us tile and the Test partner action. Decisions D-154 to D-170. Open question for Burak in the PR: D-157 (free limit). |
| M13 | Shared calendar | done | [#27](https://github.com/HyperGrapher/flove/pull/27) | Branch `m13-calendar`. #27 replaces [#26](https://github.com/HyperGrapher/flove/pull/26), which was closed when its head branch was renamed; same commits. Migrations `20261231120000_calendar.sql` and `20261231120100_dev_calendar.sql`, pgTAP `100_calendar` and `101_calendar_review` (905 tests in the full suite on the local stand-in). The calendar module (month, day list, birthday prompt, editor, detail), the Home countdown card, the Us tile, Reveal "Make it a date", the feed rows, the pushes and the Test partner actions. Decisions D-178 to D-205. The review fixes are in (see Review M13 2026-12-22). The phone test is not run yet. |
| M14 | Explore and games, part 1 | done (merged 2026-12-22) | [#32](https://github.com/HyperGrapher/flove/pull/32) | Branch `m14-explore-games`. Explore tab, game type pages, Know Me, This or That, Who's More Likely and Deep Talk Ladder from intro to results, live play, comfort level, our games, feed rows and pushes, Test partner actions. Decisions D-211 to D-220. |
| M15 | Explore and games, part 2 | done (merged 2026-12-22) | [#33](https://github.com/HyperGrapher/flove/pull/33) | Branch `m15-explore-games-2`. Same Page, Wish List and Grow Together from intro to results, the one-week experiment, What we've learned, history charts, the monthly free check-up, Test partner answers. Decisions D-221 to D-230. |
| – | Design polish outside Explore | done (merged 2026-12-22) | [#34](https://github.com/HyperGrapher/flove/pull/34) | Branch `design-polish`. Home hero with live presence, lit cards, drawn scenes, Memories timeline, Us, Jar, Letters, grouped notification settings; old card images removed. Plan: `docs/plan/design-polish.md`. Decisions D-231, D-232. |
| M16 | Explore extras | done (merged 2026-12-23) | [#39](https://github.com/HyperGrapher/flove/pull/39) | Branch `m16-explore-extras`. Weekly check-in, date ideas, What fills your cup, bucket list, repair guide, Beyond games on Explore, cups on Us, Test partner. Decisions D-241 to D-251. The fixes of the review of 2026-12-23 are in (see Review M16 2026-12-23). |
| M17 | Settings and account | done | [#44](https://github.com/HyperGrapher/flove/pull/44) | Branch `m17-settings`. `feature:settings` with profile, couple settings, language, export, unpair, account deletion, hidden events and licences; three Edge Functions; Settings from Pairing. Decisions D-254 to D-261. Phone test 2026-12-23: the day dial crashed for a day start after noon; fixed, with `DayDialTest`. |
| M18 | Widgets | done (merged 2026-12-23) | [#47](https://github.com/HyperGrapher/flove/pull/47) | Branch `m18-widgets`. Four Glance widgets with three styles, a style page, a Widgets page in Settings, silent refresh pushes. Decisions D-305 to D-314. |
| M19 | Art and motion | done (merged 2026-12-23) | [#45](https://github.com/HyperGrapher/flove/pull/45) | Branch `m19-art-motion`. New Today card, questions and reveal pages; all art drawn in code; adaptive and themed icon; loops rest off screen and with animations off. Decisions D-262 to D-267; review fixes D-278 to D-281. |
| M20 | Live location and places | done (merged 2026-12-24) | [#50](https://github.com/HyperGrapher/flove/pull/50) | Branch `m20-location`. Consent, live sharing, On my way, places, map (MapLibre), memories on the map, bot. Room 15. Decisions D-268 to D-275, D-318 to D-335. After Burak's first phone test: "Always share location", trips until you are together with pushes, last seen. After the third: private places about the partner, a push when a trip starts, memories on the map premium. |
| – | Faster checks, tests and builds | done (merged 2026-12-24) | [#57](https://github.com/HyperGrapher/flove/pull/57) | Branch `build/ten-times-faster`. `quickCheck` for Claude Code, four test shards, 67 tests and 60 reference pictures removed, work of earlier runs reused. Decision D-341. |
| – | Previews without shrinking | in review | [#58](https://github.com/HyperGrapher/flove/pull/58) | Branch `build/previews-without-shrinking`. No R8 in the dev APKs of a PR, longer tries for downloads. Decision D-342. |
| M21A | Songs: share, Today's song, Song of the moment, Our songs | in review | | Branch `m21a-songs`, on top of the plan. Server, app and tests written; deployed to flove-dev, no phone test yet, Spotify's and YouTube's live answers not tried. Room 16. Decisions D-343 to D-348. |
| M21B | Spotify as the player | in review | | Branch `m21b-spotify`, on top of `m21a-songs` (D-349). Player, connect, mini player and Play all written and tested against a pretended Spotify; the real Spotify app was not tried. Needs section I1. Decisions D-349 to D-353. |
| M21C | Search, and songs on moments | in review | | Branch `m21c-search-moments`, on top of `m21b-spotify`. Search and matching were tested against pretended answers of Spotify and YouTube; the real ones need the keys (sections I1 and I2). Room 17. Decisions D-354 to D-359. |
| M21D | Hum it | in review | | Branch `m21d-hum-it`, on top of `m21c-search-moments`. Recording and playing sound were only tested with a pretended microphone and speaker. Room 18. Decisions D-360 to D-366. |
| M21E | Guess the song | in review | | Branch `m21e-guess-the-song`, on top of `m21d-hum-it`. The plan's first step (one clip on two real phones) is open: the clip timing was only tested against a pretended Spotify. No new Room version. Decisions D-367 to D-374. |
| M21F | Spotify account: listening now, recently played, playlist | in review | | Branch `m21f-spotify-account`, on top of `m21e-guess-the-song`. Needs the two redirect addresses ending in `account` (before-you-start, I1). Signing in and every call to Spotify in a person's name were only tested against pretended answers. No new Room version. Decisions D-375 to D-382. |
| M21G | Listen together | in review | | Branch `m21g-listen-together`, on top of `m21f-spotify-account`. No setup. How close two phones are was only tested against a pretended Spotify and clock. No new Room version. Decisions D-383 to D-390. |
| M22 | Hardening | not started | | |
| M23 | Release preparation | not started | | |
| M24 | Google Play Billing | not started | | |

## Notes per milestone

(Claude Code adds a `### MNN` section here when it works on a milestone: chosen library versions, what's left, follow-ups, measured numbers like start time on the S7 Edge.)

### M00

- Done: Gradle 9.9.4 wrapper, version catalog, convention plugins, core modules, five tab modules, Navigation 3 shell with floating tab bar, EN/DE strings, adaptive icon, signing/versioning, `ciCheck`, 10 screenshot goldens in `app/screenshots/` (reviewed: modern-en and small-de).
- Versions: see D-11. Sandbox used a Maven Central mirror, see D-16.

### M01

- Done: tokens (colours, brushes, type with Plus Jakarta Sans, spacing, radii, motion, window class), ~100 Lucide icons, all components from `03-design-system.md` §5, motion helpers, `feature/devtools` gallery (debug-only launcher icon), `designTokenCheck`, 15 gallery goldens in `feature/devtools/screenshots/`, final tab bar with badge and selected pill.
- Decisions: D-18 to D-24. Not done: real backdrop blur (D-19), `HeartBurst` is only exercised in the gallery.

## Planning (done)

- 2026-12-16: design docs, 24 milestone plans, CI workflows, setup guide, prompts and art list written. Mockups in `docs/mockups/`. Decisions in `decisions.md`.
- 2026-12-22: Explore and games re-planned (decisions D-G01 to D-G13): `docs/design/13-explore-games.md`, mockups in `docs/mockups/explore-games/`, M14 split into M14 and M15, the old M15 became M16 and later milestones moved up by one (Play Billing is M24), seed decks in `content/games/`, background image list in `art/README.md`.
- 2026-12-24: Music planned (decisions D-S01 to D-S13): `docs/design/14-music.md`, mockups in `docs/mockups/music/index.html` (drawn after the app on `master`), the optional M21 became M21A to M21G and is no longer optional. Spotify is the player, Flove the remote. What the APIs can do was read in their documentation on that day; live answers were not tried.

### M02
- Backend: `supabase/` project, 7 migrations (extensions, `private` helpers, identity + couple tables, couple day functions, `is_premium`, `feed_events`/`feed_reads` + `private.emit`, realtime), RLS on every table, pgTAP tests (RLS scan, identity, couple day incl. DST, premium + feed). Passes `supabase db reset`, `supabase test db`, `supabase db lint`.
- Android: `core/network` (supabase-kt client, data sources, error mapping), `core/database` (Room v1, schema committed), `core/datastore`, `core/data` (session, profile, couple, feed repositories, `SyncDispatcher`, `RealtimeManager`), fakes in `core/testing`, start routing with "Backend not configured" and a temporary signed-out screen.
- Decisions D-25 to D-31.

### M03
- `feature/auth`: Welcome (hero, 3-slide pager, Google + email buttons), SignUp, SignIn, VerifyCode (6-digit code, 45 s resend), ForgotPassword, NewPassword, and a temporary "Onboarding comes next" screen with a sign-out button.
- Google sign-in uses Credential Manager with a SHA-256 hashed nonce. Without `GOOGLE_WEB_CLIENT_ID` the button is disabled with a note; email sign-in works either way.
- `AuthRepository` and the extended `AuthDataSource`; errors mapped to friendly EN/DE messages. No schema change; pgTAP test `040_auth_profiles` covers profiles for Google-like and email sign-ups.
- Needs from Burak for Google: `docs/setup/before-you-start.md` section D (OAuth clients, Supabase Google provider, email templates with `{{ .Token }}`, secret `GOOGLE_WEB_CLIENT_ID`).
- Decisions D-33 to D-37.

### M04
- Backend: migration `20261217100000_pairing.sql` (`together_since`, invite attempts, `create_invite`, `preview_invite`, `accept_invite`, `unpair`, `set_onboarding_step`, `set_together_since`, `avatars` and `couple-media` buckets with policies, `couple_members` in realtime). pgTAP `020_pairing` (65 tests).
- Android: `feature/onboarding` (Name, Photo, Start date, Pair), `feature/pairing` (my code, enter code, preview, errors), avatar processing + upload worker, `flove://invite/{code}` links, routing in `AppStart`, Home with both avatars and days together, heart burst after pairing. Room v2.
- Decisions D-38 to D-46.

### M04A
- Flove B: build type `partnerB` (`com.hypergrapher.flove.b`, label "Flove B", violet icon with a rose "B"), same code and backend; CI builds, signs and publishes both APKs to `dev-pr-N` and lists both in the PR comment; `partnerBVariantCheck` in `ciCheck`; Google sign-in off in B until `FLOVE_B_GOOGLE=true`.
- Test partner bot: migration `20261217110000_dev_partner.sql` (`private.dev_bots`, `require_tester`, five `dev_*` functions, `dev_run_action` / `dev_pending_actions` as extension points), pgTAP `050_dev_partner` (31 tests); `Dev` button + Test partner screen in `feature:devtools` (EN/DE), `DevPartnerRepository`, tests and screenshots.
- Docs: `docs/setup/testing-alone.md`, plan files of M05-M16/M19 note the bot. Decisions D-47 to D-50.

### M07
- **Sandbox Maven Central mirror (D-79):** Robolectric could not resolve `nativeruntime-dist-compat` from Maven Central (HTTP 429), so every Robolectric test was blocked. On Burak's instruction Gradle uses Google's mirror `maven-central.storage.googleapis.com/maven2` through `~/.gradle/init.d/maven-mirror.gradle`, outside the repository. This is the D-16 setup again: if the sandbox is reset, recreate the init script before running tests. CI is unaffected.
- **Firebase (D-77):** configured in code from BuildConfig values read from `google-services.json`; the plugin is not used.
- **Sync (D-78):** `SyncWorker` is not expedited.
- **Open items:** ritual reminder row is a placeholder ("Coming soon"); the pre-prompt is hidden for the rest of the session after "Not now".

### Review 2026-12-17
Fix PR: `fix-review-2026-12-17` (decisions D-65 to D-76). Not changed in that PR, with the milestone that should pick it up:

- **M13 (partly):** no listener for `ACTION_TIME_SET` / `TIMEZONE_CHANGED` while a screen is visible; the rollover is checked on `ON_START` and by the timer with retries. M08.
- **M16 (partly):** history keeps its "Load more" button inside the scrolling column instead of a `LazyColumn`; loads are guarded and deduplicated. M06 follow-up when history grows.
- **L6, L18, L24, L25, L27, L28, L29, L30, L31:** screens and design-system polish (date formats keyed on locale, animation read in `graphicsLayer`, accessibility targets, `designTokenCheck` for `CONST.dp`). With the next milestone that touches those screens.
- **L9, L12, L13, L16, L17, L19:** data-layer details (optimistic rollback, signed-URL mutex, server-side invite check, fakes that hide failures, error logging, bitmap recycling). M08/M09.
- **L22:** onboarding Back handling and offline start. M16.
- **L26:** infinite transitions with animations off. Done in M19 (D-264).
- **L34, L35:** release APK settings and R8 keep rules / HTTP engine; check a minified build before M22.
- **L36:** `hiltViewModel` deprecation (`hilt-navigation-compose`). Own PR.

### M08
- **Done:** feed screen and chips, Needs-you rules (`NeedsYouRules`, unit tests), couple-day grouping and thread collapse, filter sheet with type multi-select and time range, filters saved per user, date pill (design system, in the gallery), New activity pill, Feed tab badge, row navigation through `openTarget`, read marks on this phone and `mark_feed_read` / `mark_all_feed_read` (pgTAP `085_feed`), Test partner `respond_pending` (pgTAP `086_dev_respond_pending`, CI only), feed screenshots.
- **Left out, in the follow-up PR (D-85):** Paging 3 with RemoteMediator, server read state pulled back to other phones, feed ViewModel tests (the `runTest` setup hung and was replaced with filter-store tests).
- **Known:** the onboarding date-picker screenshot was removed because its golden changes daily (the picker marks the system's today).
- **CI:** `tests-only` was on PR #15 while the milestone was in progress (D-83). Removed on the final push, which builds the dev APK for the phone test.

### Review M08 2026-12-18
Fix PR against `m08-feed` (decisions D-86 to D-93): H1 to H4, M1 to M8, L1 to L8 and the visual differences V1 to V12 of `docs/reviews/review-M08-2026-12-18.md`. Backend: migration 20261225100000 (`get_daily_set_of_item`, `mark_read` also reads feed rows), pgTAP `087_feed_review`. Room 5 to 6 (`feed_reads.synced`).

- **Not done:** L3 `env.close()` stays out of `PremiumViewModelTest` and `DevToolsViewModelTest`: commit 4829a54 removed it on purpose to fix a race, and it could not be re-verified here. The feed ViewModel tests are back (`FeedViewModelTest`). L5 moved to M18 (D-93). The Unread chip uses the eye icon (the mockup's dot has no icon in the design system). Relative times update on the next list change, not on a timer.
- **Not verified in the sandbox:** Robolectric tests, the screenshots and `supabase test db` could not run here (Maven Central answered 429 for `nativeruntime-dist-compat`, and Docker is not available); CI runs them.

### Review M09 2026-12-18
Fix commits on `m09-tonight` (decisions D-102 to D-104): H1 to H4, M1 to M7 and the lows below of `docs/reviews/review-M09-2026-12-18.md`. Backend: migration 20261227100000 (couple lock, reminder window, appreciation text, one push per Tonight save, bot Tonight in "do everything"), pgTAP `061_rituals_review`.

- **Fixed:** L1, L2, L3, L4, L5, L6, L7, L8, L9, L10, L11, L12, L13 (L12: D-97 reworded).
- **Not tested:** the couple lock under real concurrency (pgTAP has one session; the lock is checked in the function text).
- **Not verified in the sandbox:** `supabase test db` (no Docker); CI runs it.
- **Moved:** the mood-note limit (server 280, design 140) waits for the note UI (L9).

### Review M09 2026-12-19
Share your feeling (`docs/reviews/review-M09-2026-12-19.md`, H1 to H3; decisions D-105 to D-108). Migration 20261228100000: `moods.cleared_at`, `feelings_state()`, `clear_mood()`, `ask_feeling()`, `mood` in the push arguments, `rate_day` without a mood, `tonight_state()` without moods, `share_feeling` and `ask_feeling` bot actions; pgTAP `062_feelings.test.sql`. App: feeling sheet, Home partner card, feed rows, push texts, `OpenTarget.Feeling`.

- **Fixed:** H1 (feelings any time, no link to the rating), H2 (12 hours or day end), H3 (Ask how they are asks, it does not nudge).
- **Not verified in the sandbox:** `supabase test db` (no Docker); CI runs it.
- **Needs you for a feeling question** is computed when the feed list changes, so it ends at the next refresh after 12 hours.

### Review M12 2026-12-21
`docs/reviews/review-M12-2026-12-21.md` (C1, H1 to H4, M1 to M8, L1 to L12; decisions D-171 to D-177, D-157 and D-170 changed). Migration 20261231110200: `update_letter_draft` with `p_clear_photo` and the own-photo check, `delete_letter_draft`, the free limit of unopened letters in `seal_letter` (D-157), pgTAP `091_letters_review.test.sql`.

- **Fixed:** C1 (the app no longer jumps to Home when it goes to the background; forms keep their input), H1 to H4, M1 to M8, L1 to L8, L10, L11, L12.
- **Not verified in the sandbox:** `supabase test db` (no Docker; CI runs it), the photo picker and the process restart on a real phone.
- **For M16:** unpairing and account deletion must wipe the Room cache (`letters`, `feed_*`, `memories`) or the next sign-in shows the old couple's rows until the first refresh (L9); the sign-out already clears Room.
- **For M21:** photo objects of a failed upload that no letter points to are cleaned up by a job (L11, D-173).
- **Not done:** withdrawing a sealed letter (not decided, D-157); the sign-in screens do not keep their input (D-176).

### Review M13 2026-12-22
`docs/reviews/review-M13-2026-12-22.md` (H1, H2, M1 to M9, L1 to L15; decisions D-196 to D-205). Migration `20261231120200_calendar_review_fixes.sql`, pgTAP `101_calendar_review`. App: occurrence-aware detail and links, the self-updating "together" card, all-day reminders, the editor (kept input, discard sheet, keyboard, together switch), "Coming up", visible errors.

- **Fixed:** H1, H2, M1 to M9, L1 to L10, L13 to L15; Burak's three decisions.
- **L11 (M16):** a screen to bring hidden automatic events back; named in M16's plan.
- **L12:** day cells are read out with their date and event count; the zone note still shows the raw zone id.
- **Not verified in the sandbox:** `supabase test db` (no Docker; the suite ran against a local Postgres stand-in, CI runs the real one), the keyboard and notifications on a real phone.


### M13 follow-up 2026-12-22
`docs/prompts/followup-M13-2026-12-22.md` (decisions D-206 to D-208). Migration `20261231120300_calendar_followup.sql`, pgTAP `102_calendar_followup`.

- **Done:** quiet reminders, "Just me" events reach the partner, Home "Coming up", German "Nächstes Mal zusammen".
- **Not verified:** the cause of the missing reminder (no flove-dev access), `supabase test db` (local Postgres stand-in), a phone.
- **Not reproduced:** the missing feed row for the partner; the catch-up tests pass without a fix.

### Review M11 2026-12-20
`docs/reviews/review-M11-2026-12-20.md` (H1 to H4, M1 to M8, L1 to L10; decisions D-143 to D-152). Migration 20261231100200: storage insert/update rules, photo positions, one photo row per batch, `ask_memory_side` and its push.

- **Fixed:** H1 to H4, M1 to M8, L1 to L6, L8, L9.
- **Decision only:** L7 (no remove-my-side function, D-151).
- **For M16:** unpairing and account deletion must delete the couple's whole storage folder (`{couple}/memories/...`), not only the files the app knows about (L10).
- **Not verified in the sandbox:** `supabase test db` (no Docker; CI runs it) and photos on the phone (screenshots show none, D-140).

### Review M10 2026-12-20
`docs/reviews/review-M10-2026-12-20.md` (H1, M1 to M4, L1 to L9; decisions D-121 to D-126). Migration 20261230100000: `run_start` and `milestone_run_start`, `streak_open`, a cheaper `close_streak_days`, freezes clamped, the answers trigger on insert only.

- **Fixed:** H1, M1, M2, M3, M4, L1 (D-124), L2, L3, L4, L5, L6 (D-126, no backfill), L7, L8, L9.
- **Not verified in the sandbox:** `supabase test db` (no Docker); CI runs it.
- **Not done:** `close_streak_days` as a procedure that commits per couple (D-123).

### M09 notes
- **Done:** backend (rituals, appreciations, nudges, reminder cron, dev bot actions), model and feed rules, data layer and day-rating cache, Tonight screen, partner rating panel with blur, appreciation composer and limit sheet, Home cards (partner mood, Tonight, Thinking of you, hero heart with toast and haptic), feed rows, push channel, notification settings with the ritual reminder, and screenshots.
- **Decisions:** D-94 to D-101.
- **Not verified on device:** the ritual reminder arrives at its time, the partner's blur on Android 12 and up, and nudges on the phone.
- **Open for Burak:** whether the ritual reminder should default on (D-94).

- Phone test fixes (2026-12-22, D-209): an event without an end is past once it starts; past events are dimmed in the calendar.

### M14
- **Backend:** migrations `20261231130000_games.sql`, `20261231130100_dev_games.sql` and the content migration for 8 decks. pgTAP covers the catalog, drawing, reveal rule, snapshots, limits and the bot.
- **Android:** `core/designsystem/games` (marks, cards, inputs, reveal, results, all in the gallery), games data layer (one document per round in Room, an offline answer queue, the live room), `feature/explore` (Explore, type page, deck sheet, our games) and `feature/games` (intro, play, waiting, reveal, results, past round, threads).
- **Images:** `art/generated/` is empty, so every background is the code-made placeholder. `python3 tools/art/convert.py` converts images once they exist.
- **Left for M15:** the other three types, What we've learned, the history charts.
- Decisions D-211 to D-220.

### M15
- **Backend:** migrations `20261231140000_games_part2.sql` (growth wishes, experiments, pause word, results of the three types, monthly check-up, `learned_summary`, history timeline), `20261231140100_dev_games_part2.sql` (Test partner), `20261231140200_content_v3.sql` (6 decks, 104 prompts) and `20261231140300_round_prompt_key.sql`. Privacy is proved in `113_games_private.test.sql`, results and experiments in `114_games_part2.test.sql`.
- **Android:** new inputs, reveal parts and charts in `core/designsystem/games` (all in the gallery), the three games in `feature/games`, What we've learned and the history charts in `feature/explore`, the experiment card and the wish sheet in `core/ui`, feed row `game_experiment_set`.
- **Left for M16:** bucket list, repair guide link and the check-in question about the experiment.
- Decisions D-221 to D-230.

### M16
- **Backend:** migrations `20261231170000_explore_extras.sql`, `20261231170100_dev_extras.sql` (Test partner) and `20261231170200_content_v4.sql` (6 questions, 120 ideas, 7 ways, 5 steps). pgTAP `120_explore_extras` and `121_dev_extras`.
- **Android:** new module `feature:extras`, `ExtrasRepository`, components in `core/designsystem/games` (all in the gallery), `core:ui/games` with the page frame, thread sheet and wish buttons shared with the rounds.
- **Not verified:** a phone.
- Decisions D-241 to D-248.

### M17
- **Backend:** migrations `20261231190000_settings_account.sql`, `20261231190100_dev_settings.sql` and `20261231190200_hidden_event_days.sql`, pgTAP `130_settings_account`, Edge Functions `delete-account`, `export-data` and `purge-files` (Deno tests, and one run against the local stack).
- **Android:** new module `feature:settings`; the notification settings moved there from `feature:home`, and Home lost its temporary menu. Room 12 to 13 (the waiting day rule). `DayDial` and the scenes Chest, Parting and Balloon in the design system.
- **Not verified:** a phone, and signing in again with Google.
- Decisions D-254 to D-261.

### M18
- **Backend:** migration `20261231200000_widget_refresh.sql`, pgTAP `140_widget_refresh` (run against the local stack).
- **Android:** new module `widget` on Glance 1.2.0; the faces are drawn in `core/designsystem/widgets`. `WidgetDataRepository`, Room 13 to 14.
- **Not verified:** a phone. A launcher's own behaviour (adding, resizing, replaying the animations) can't be tested here.
- Decisions D-305 to D-314.
- M18 and M20 both used Room version 14 while they were built. Clear Flove's storage (or uninstall) before installing this APK over a `dev-pr-50` build, and the other way round. M20 is at version 15 since it took over master, so it installs over an M18 build; only the first `dev-pr-50` builds (version 14) have to be removed.

### Review M18 2026-12-23
Fixed in PR #47: H1 (Room stays at 14, see M18 above), M1 to M5 and L1 to L7 of `docs/reviews/review-M18-2026-12-23.md` (decisions D-315 to D-317; D-305 and D-308 updated; M4 is the renumbering). L8 needed no change. Migration `20261231220000_widget_review_m18.sql`, pgTAP `142_widget_review`. Nothing is left for a later milestone.
- **Not verified:** a phone (picture budget on the S7 launcher, language switch, German date).

### Review M16 2026-12-23
Fixed in PR #39: H1, M1 to M4, L2 to L9. L1 is documented in D-243 ("Let's change it" counts as not tried). Also fixed: Start on last week's check-in opened this week's instead.
- **L10 (no change):** a round's refresh holds the lock of the answer queue. Compare versions instead if answers feel slow in the phone test.

### Review M14 2026-12-22
`docs/reviews/review-M14-2026-12-22.md` (H1, H2, M1 to M5, L1 to L10; decisions D-233 to D-238, D-213 changed). Migration `20261231150000_games_review_m14.sql`, pgTAP `115_games_review_m14`, Room 11 to 12.

- **Fixed:** H1, H2, M1 to M5, L1 to L5, L7, L8, L10.
- **Decision only:** L6 (one reaction row per round and person, D-213).
- **L9:** the write case was already in `110_games`; `115` adds the read case.
- **Not verified:** a phone.

### Review M15 2026-12-22
`docs/reviews/review-M15-2026-12-22.md` (PR #36). Decisions D-239, D-240; D-223 to D-225 changed. Migration `20261231160000_games_part2_review_m15.sql`, pgTAP `116_games_part2_review_m15`.

- **Fixed:** H1, M1 to M5, L1, L3 to L18.
- **Already held, test added:** L2 (Next is off until three are picked again), L19 (the wish stays in the field after a refused finish).
- **Not verified:** a phone (M3 and M4 need the S7).

### Review design-polish 2026-12-23
Fixed in the branch `fix-review-design-polish-2026-12-23`: M1, M2 and L1 to L9 of `docs/reviews/review-design-polish-2026-12-23.md` (decisions D-295 to D-299). The heartbeat part of M1 was already done by the M19 fix (D-279), as was the caching of the question scenes and the crown in L1 (D-281). Nothing is left for a later milestone.
- **Not verified:** a phone (tab switch without stutter, warmth with Home open).

### Review M19 2026-12-23
Fixed in PR #45: M1 to M4 and L1 to L14 of `docs/reviews/review-M19-2026-12-23.md` (decisions D-278 to D-281). Nothing is left for a later milestone. The unused legacy `mipmap-<dpi>/ic_launcher*.png` files stay (part of L3): `tools/icons/make_icons.py` writes them and `partnerBVariantCheck` requires Flove B's. M20 places `Scene.Pins` on the location consent screen and the empty Places list.

### Review M17 2026-12-23
Fixed in the branch `fix-review-M17-2026-12-23`: H1, M1 to M3 and L1 to L11 of `docs/reviews/review-M17-2026-12-23.md` (decisions D-285 to D-289). Nothing is left for a later milestone. Migrations `20261231230000_settings_review_m17.sql` and `20261231230100_export_membership_stamp.sql`, pgTAP `131_settings_review`.
- **Not verified:** a phone, the deployed Edge Functions (Deno tests run against fakes).

### Review M20 2026-12-24
Fixed in PR #50: H1, H2, M1 to M6, L1, L2 and L4 to L13 of `docs/reviews/review-M20-2026-12-24.md` (decisions D-331 to D-335). M1 the other way round, as Burak decided: places go on in "On my way only", and the texts say so (D-333). L3 (two decisions numbered D-320) is solved: M20 keeps D-320, and PR #54 took D-340. Nothing is left for a later milestone.

### Phone test 2026-12-23
- A picked profile photo was always rejected ("This photo can't be read"): the size-only decode returns no bitmap on a phone and was read as a failure. Fixed, with a test that decodes as a phone does.
- The floating "Dev" button is removed; testers use Settings → Developer (D-340).
- Review of these fixes (`docs/reviews/review-phone-test-2026-12-24.md`), all fixed: set-up's Pair step leads to Settings; DevTools opens without the server; a photo upload can be repeated; a refused photo is logged; guides updated (D-340).
- **Don't install `dev-pr-54` or a new `v0.1.n` over a `dev-pr-50` build:** the phone's database there is version 15, on `master` it is 14. #54 is merged and `master` is in `m20-location`, so both are tested on the newest `dev-pr-50`, which installs over the one on the phone.
- Still to do after M20 (#50) is merged: the couple's day starts at 04:00 by default, for new and existing couples.
