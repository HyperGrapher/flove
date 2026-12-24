# M22: Hardening

**Goal:** the app is fast on the Galaxy S7 Edge, accessible, resilient to bad networks and process death, and reviewed for security before going to Play.

**Depends on:** M21D (or the last of M21A to M21D that Burak wants before the release). **Branch:** `m22-hardening`.

**Read first:** `01-architecture.md` §6, §8, §9; `03-design-system.md` §9; `10-testing.md`.

## Scope

**In:**
1. **Performance:** Baseline Profile module (`:baselineprofile`, generator runs on a GitHub-hosted emulator job only if stable; otherwise write the profile rules by hand for startup and main scrolls and commit `baseline-prof.txt`), R8 full mode check, startup audit (no work in `Application.onCreate` beyond Hilt; lazy Supabase client), Compose stability (`@Immutable`/`@Stable` on UI models, stability config file, compiler reports in a debug task), image memory (Coil size limits, `allowHardware` defaults), list keys and `contentType` everywhere.
2. **Resilience:** process death on every screen (`SavedStateHandle` for inputs), airplane mode on every screen (cached content + Offline pill), Realtime reconnect, token refresh failures route to sign-in gracefully, WorkManager constraints (network) for uploads.
3. **Accessibility:** TalkBack labels, roles, focus order, touch targets ≥ 48 dp, font scale 1.3 and 2.0 checks on key screens (screenshots at `small-en-fs130`, `modern-en-fs200`), contrast check of `text3` usages.
4. **Security review:** RLS audit (every table and storage bucket, a pgTAP test listing policies), Edge Function auth checks, no secrets in logs, `android:allowBackup` rules (exclude tokens/DB from backup or `fullBackupContent` rules), network security config (HTTPS only), exported components audit, deep link validation, dependency update and `./gradlew dependencies` review.
5. **Crash and error visibility without third-party SDKs:** an uncaught exception handler that stores the last crash summary locally and shows a "Flove closed unexpectedly, copy details?" card on next start (testers can paste it into a PR comment).
6. **Lint and detekt:** zero warnings policy for new code; baseline files for anything left with reasons.

**Out:** new features.

## Tests

- Screenshot matrix extended (font scales).
- Macrobenchmark only if an emulator job works in CI; otherwise manual timing on the S7 Edge: cold start, Home → Questions, Feed scroll (document numbers in `PROGRESS.md`).

## Acceptance criteria

- Cold start on the S7 Edge under 2.5 s, warm under 1 s (measured by Burak with a stopwatch or `adb shell am start -W` if he has a PC with adb).
- No jank in Feed and Memories scroll on the S7 Edge (subjective check by Burak).
- TalkBack can complete: sign in, answer a question, rate the day.
- Security checklist in the PR fully ticked.

## Phone test script

1. S7 Edge: force stop Flove, open it, time to Home. Scroll Feed and Memories fast.
2. Turn on airplane mode, open each tab: cached content and an "Offline" pill, no crash; turn it off → content refreshes.
3. Developer options → "Don't keep activities" on: type in an editor, switch apps, come back → text still there.
4. Turn on TalkBack and answer one question.
