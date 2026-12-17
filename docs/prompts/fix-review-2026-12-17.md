# Prompt: fix the findings of the 2026-12-17 review

Paste the part between the lines into a **new** Claude Code session (same `flove-android` environment). It fixes the review in one PR before the next milestone. If you'd rather keep PRs small, paste it twice and say "Part A only" the first time and "Part B only" the second time.

---

Fix the findings of the code review in `docs/reviews/review-2026-12-17.md` (High H1–H6, Medium M1–M23, Low L1–L36). This is a fix PR, not a milestone.

Read `CLAUDE.md`, `docs/progress/PROGRESS.md`, `docs/progress/decisions.md` and the whole review first. Then `git fetch origin && git checkout master && git pull` and branch `fix-review-2026-12-17`. Follow the workflow in `CLAUDE.md`: meaningful commits, draft PR early (title `Fix: review 2026-12-17`), `./gradlew ciCheck` before each push, `supabase db reset && supabase test db` when Docker works, look at the screenshots (including `small_de`), subscribe to the PR and fix CI failures in the same PR. Don't merge.

Rules for this PR:
- **Backend changes go into new migrations only** (forward-only; never edit an existing migration). Use `create or replace function` for changed functions and keep their signatures unless the review says otherwise. Every changed or new function gets pgTAP tests.
- **Before you fix a finding, confirm it in the code.** The review was done by reading only; if a finding is wrong or already fixed, skip it and say so in the PR description with the finding's id. Findings marked *Needs check* (M6, M7, M12, M20, L35): check the library source or behaviour first (for example the supabase-kt sources in the Gradle cache, a Robolectric test, or a log line I can read on the phone) and only fix what you can confirm; otherwise add what I should look for to the phone test script.
- Each fix gets a test where a unit, Robolectric, screenshot or pgTAP test can show it. Name the finding id in the test name or a comment.
- Record any decision the review leaves open in `decisions.md` (next free `D-NN`).
- Don't add dependencies unless a fix needs one (then record why).

**Part A, in this order (one commit or more per item):**
1. **H1** time zone and language: new migration with `set_my_locale_and_timezone(locale, timezone)` (validates against `pg_timezone_names`, updates the profile, sets the couple's time zone while it is still `'UTC'`), `set_couple_timezone(timezone)` for M16, and a revoke of the direct `locale`, `timezone` and `onboarding_step` update grants on `profiles` (L5; first check that the app never writes those columns directly). App: send `locale` in the sign-up metadata (email and Google), and call the RPC after sign-in and on app start when the phone's zone or app language differs from the cached profile. Tests on both sides.
2. **H2, H3, H4, H5, M6** sign-out and user switch: wipe the cache whenever the user id changes or the session ends (owner id in DataStore), the order close realtime → sign out (falling back to a local session clear when offline) → wipe, filter `CoupleDao.observeCurrent()` by the member, give the auth/onboarding/pairing routes a `ViewModelStoreOwner` per user (or user-keyed VMs), put the owner id in the avatar work and cancel it plus delete `avatar-uploads/` on sign-out, wait for the session in the worker instead of failing. Make the fakes behave like the real classes (L16). Add a test that signs out A, signs in B and checks nothing of A is visible.
3. **H6** `PackageInfoCompat.getLongVersionCode`, and lint on every module in `ciCheck` with `NewApi` as an error. Fix whatever else lint then reports (if that is a lot, fix the errors and list the warnings in the PR).
4. **M1** lock the set row in `submit_answer` and make the first insert idempotent; pgTAP test for a double call and for `questions_completed`.
5. **M2, M3** rewrite `fill_daily_set` with one "last seen" CTE, and make `get_today_set` read before it inserts. Keep the selection rules exactly as they are; extend the existing pgTAP tests to prove it (unseen first, one per kind, depth mix, premium only for premium couples).
6. **M4** tell the other partner when the couple ends (realtime broadcast or a `couple_ended` event before ending it) and route the app back to Pairing on any `NotPaired` error.
7. **M5** gate `private.require_tester()` on a server setting that only flove-dev has. Do **not** insert that setting in a migration: write the one-line SQL I must run in the flove-dev SQL editor into `docs/setup/before-you-start.md` (section E) and into the PR description, and make sure my testing keeps working once I run it.

**Part B (the rest), after Part A is pushed and green:**
8. **M7–M11** realtime catch-up after every (re)subscribe with a timeout, `replace` the couple row and clear couple-scoped tables when the couple changes, batch realtime signals, `get_my_couple()` RPC (one call instead of four), feed paging by `(created_at, id)` with full timestamps.
9. **M12–M20** check the tab-switch behaviour and fix it if confirmed, rollover refresh on `ON_START` with retry, `imePadding` on Questions, drafts kept in saveable UI state, `LazyColumn` for history with one guarded load job, Reveal collecting only while visible, `BackHandler` and a persisted flag on New password, Credential Manager called from the composable, `sdk = [26]` screenshots for the gallery and key screens, and a pre-Android-9 glow that follows the element's shape.
10. **M21–M23** pin the Supabase CLI, fail a PR that changes an already-pushed migration, one Gradle invocation in CI, signing secrets only in the signing step, third-party actions pinned by SHA.
11. **Lows L1–L36**: fix the ones that are small and safe. List any you leave for a later milestone, with the milestone, in `PROGRESS.md` under a `### Review 2026-12-17` note.

**Finish:** PR description from `docs/prompts/pr-template.md`, with a table of every finding id → fixed / skipped (why) / moved to milestone, and a phone test script that covers at least: a German phone gets German questions; the new day starts at local midnight; sign out and sign in as the Flove B account shows nothing of the first account; picking an avatar, closing the app and reopening it uploads the photo; App info in the dev tools opens on the S7; two quick taps on Submit; the keyboard doesn't cover a written answer. Update `PROGRESS.md` and `decisions.md`. Mark the PR ready when CI is green.

---
