# Testing, and how Claude Code sees its own work

Claude Code runs in a cloud Linux sandbox with no phone, no emulator display and no GPU. It cannot tap through the app. This file is the honest answer to "how does it avoid coding blind": it renders every screen to PNG files on the JVM and **looks at them** (Claude Code can read images with its Read tool), it tests logic and the database without a device, and the real device check is done by Burak and his girlfriend with the dev APK from each PR.

## 1. The layers

| Layer | Tool | Runs where | What it proves |
|---|---|---|---|
| Unit tests | JUnit 5 (or JUnit 4 where Robolectric needs it), kotlinx-coroutines-test, Turbine, MockK | Sandbox + CI | ViewModel state, repository logic, mappers, rules |
| Room tests | Robolectric + in-memory Room | Sandbox + CI | DAO queries, feed "Needs you" query |
| Screenshot tests | **Roborazzi** + Robolectric (native graphics mode) + Compose | Sandbox + CI | What each screen and component looks like, on a small and a modern phone, in English and German |
| Compose UI tests | `createComposeRule` on Robolectric | Sandbox + CI | Clicks, navigation inside a feature, input validation |
| Database tests | pgTAP via `supabase test db` (local Supabase in Docker) | Sandbox + CI | RLS, reveal rules, limits, RPCs, triggers |
| Edge Function tests | `deno test` | Sandbox + CI | Push building, billing verification (mocked) |
| Static checks | ktlint via Spotless, detekt, Android Lint, `supabase db lint` | Sandbox + CI | Style, common bugs, missing translations |
| On-device | Dev APK on Burak's S7 Edge and his girlfriend's phone | Their phones | Real rendering, performance, push, sign-in, camera/photo picker, location, widgets |

No instrumented (`androidTest`) tests on an emulator in CI for v1: GitHub-hosted emulators are slow and flaky and would not run in the Claude Code sandbox. A small emulator smoke test may be added in M22 if it proves stable.

## 2. Screenshot tests (the main way Claude "sees")

### Setup

- Roborazzi Gradle plugin on every module with UI. Tests in `src/test/kotlin/.../screenshots/`. Robolectric with `@GraphicsMode(NATIVE)` and `@Config(sdk = [34])` or the newest SDK Robolectric supports.
- A shared helper in `core/testing`: `captureScreen(name, device, locale, fontScale) { Content() }` wraps the content in `FloveTheme`, sets the size and density, locale and font scale, and calls `captureRoboImage`.
- Devices (qualifiers):
  - `small`: `w360dp-h640dp-xxxhdpi` (Galaxy S7 Edge)
  - `modern`: `w411dp-h891dp-xxhdpi` (typical 2024+ phone)
- Matrix per screen: `modern-en` and `small-de` always (German on the small screen is the worst case), plus `small-en-fs130` (font scale 1.3) for screens with dense text. Component gallery: `modern-en` only.
- Screenshots render **state**, not the real app: each screen has a stateless `XxxScreen(state, onEvent)` composable, and tests pass fake states (content, empty, loading, error, "waiting for partner", premium/free). ViewModels are not used in screenshot tests.
- Images (avatars, memory photos) use fixed test drawables in `core/testing`; Coil is replaced by a fake image loader.
- Time is fixed (`2026-12-16T18:00` in `Europe/Berlin`) so dates in screenshots are stable.

### Golden files

- Recorded images live in `app/screenshots/` and `feature/*/screenshots/` (committed). File names: `<Screen>_<state>_<device>_<locale>.png`, e.g. `Home_waitingForPartner_small_de.png`.
- `./gradlew recordRoborazziDebug` writes them; `verifyRoborazziDebug` compares and fails on differences; `compareRoborazziDebug` writes diff images.
- **Workflow for Claude Code on every UI change:**
  1. Write or change the screen and its fake states.
  2. Run `./gradlew :feature:x:recordRoborazziDebug`.
  3. **Open the PNGs with the Read tool and look at them**: compare against the mockup's design notes and `03-design-system.md`, check the small German version for clipping, overlap, truncation, wrong colours, and contrast.
  4. Fix and repeat until it looks right.
  5. Commit the updated goldens with the code. Reviewers (and Burak) see image diffs in the PR.
- CI runs `verifyRoborazziDebug` (fails if goldens are stale) and publishes all screenshots of the PR to the PR (see `11-ci-cd.md`), so Burak can look at them on his phone before installing.

### Known limits (be honest about these)

- Robolectric renders with the host's Skia, not a phone's GPU: fonts, shadows and anti-aliasing can differ slightly from a real device. Blur (`RenderEffect`) needs API 31+ and may not render in Robolectric; the API 26 fallback is what screenshots show by default.
- Animations are captured as single frames (tests can set the clock to a frame).
- MapLibre maps do not render in Robolectric (no OpenGL); the map screen tests use a placeholder in place of the map.
- Glance widgets: test the widget content with Glance's `glance-appwidget-testing` / `runGlanceAppWidgetUnitTest` and screenshot a Compose preview of the same layout; real widget rendering is checked on the phone.
- Performance, push delivery, Google sign-in, real photos, location and battery cannot be verified in the sandbox.

### Pushed screens in the shell (review M09 H3)
Every pushed screen has a screenshot inside `MainShell` (`DetailInShellScreenshotTest`) with system-bar insets (`captureScreen(systemBars = true)`), and every sticky action or last list row has a bounds check (`assertNotUnderTabBar`, `assertLastContentClearOfTabBar`). Isolated screen screenshots cannot show a tab bar covering content.

## 3. Logic tests

- Every ViewModel: initial state, each event, error mapping, loading, and success. Use fake repositories from `core/testing` (no mocks of our own interfaces where a fake is simple).
- Repositories: test against an in-memory Room and a fake `SupabaseDataSource` interface (thin wrapper over supabase-kt) so no network is needed.
- Rules computed in the app (feed grouping, "Needs you", countdown text, relative time, streak week strip rendering) have table-driven tests.
- Coverage is not a goal by itself; every bug fixed gets a test.

## 4. Database tests

- pgTAP files in `supabase/tests/database/`, numbered per area (`010_identity.test.sql`, `020_questions.test.sql`, ...).
- Helpers: `tests.create_user(email) returns uuid`, `tests.authenticate_as(uuid)`, `tests.make_couple(a, b) returns uuid`, `tests.clear_auth()`.
- Every table: RLS enabled (one test that scans `pg_tables` and fails for any public table without RLS).
- Every RPC: happy path, each `FLOVE:` error, the non-member case.
- Every reveal rule: hidden before, visible after.
- Every limit: free blocked at the limit, premium not.
- Every emitting function: the right `feed_events` row, with no hidden values in `payload`.
- In the sandbox: `supabase start` (Docker), `supabase db reset`, `supabase test db`. If Docker is not available in a session, say so in the PR and rely on CI.

## 5. Manual tests on the phones

Each milestone file in `docs/plan/` ends with a **phone test script**: short numbered steps for Burak (S7 Edge, Android 8) and his girlfriend (a newer phone), with what they should see. The PR description copies it. They report problems as PR comments; Claude Code fixes them in the same PR.

A dev APK from a PR talks to the shared `flove-dev` Supabase project, so both phones can test pairing and partner features with real accounts.

## 6. Definition of done for a milestone PR

- All checks green: `spotlessCheck detekt lintDebug testDebugUnitTest verifyRoborazziDebug` and the Supabase job.
- New and changed screens have screenshots (modern-en, small-de) committed, and Claude Code has looked at each one.
- New strings exist in English and German.
- Migrations applied to `flove-dev` by CI without errors.
- `docs/progress/PROGRESS.md` updated; deviations recorded in `docs/progress/decisions.md`.
- The PR description has: summary, screenshots link, the phone test script, and anything Burak must set up.

## 7. Tests that earn their time (D-341)

Every test runs hundreds of times, on the coding agent's machine and in CI. Before adding one, and when one gets in the way:

- **No sleeps.** `captureScreen(settleMillis = …)` moves the test's own clock. For work on another thread use `waitUntil { … }` or `state.first { … }`.
- **A screenshot shows a picture no other test shows.** Two states that differ by one word or one line need one picture; test the word where it is chosen. If the difference is below the fold, use `scrollToEnd = true`, otherwise the picture proves nothing.
- **The component gallery is `modern-en` only** (§2). The feature screens show the same components in German on the small phone.
- **Tester-only pages** (`feature/devtools`) get one picture per page, not one per state.
- **No test that repeats a constant or an enum's size.** It fails only when someone changes the value on purpose.
- **A rule is tested once, at the lowest layer that has it.** The layers above test what they add.
- **Android version:** tests run on API 35 (`robolectric.properties` in `core:testing`). Name another one with `@Config(sdk = [26])` only for a real difference on Android 8; each extra version in a module costs about five seconds.
- **Two phones, two classes:** a class that runs every screen on both phones is an abstract class with one subclass per phone, so Gradle runs them side by side.
