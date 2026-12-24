# M00: Skeleton and CI

**Goal:** an installable, signed Flove APK from every PR, with the module structure, the 5-tab shell, English and German, the app icon, screenshot testing and all quality checks in place. No backend yet.

**Depends on:** nothing. **Branch:** `m00-skeleton`.

**Read first:** `docs/design/01-architecture.md` (§1–3), `03-design-system.md` (§2, §5 tab bar, §7 icon), `08-i18n.md`, `10-testing.md`, `11-ci-cd.md`, `docs/setup/claude-code-environment.md`, mockup `04-home.html` (tab bar only).

## Scope

**In:** Gradle setup, version catalog, convention plugins, core modules, five tab feature modules with placeholder screens, Navigation 3 shell with a simple floating tab bar, theme stub with the real colours, EN/DE strings and per-app language config, adaptive app icon and splash, signing and versioning, `ciCheck` with Spotless/ktlint, detekt, Lint, unit tests, Roborazzi, string resource check, `.gitignore`, `CLAUDE.md` updates if needed, progress docs.

**Out:** real design system components (M01), Supabase (M02), auth (M03), Firebase (M07). Do not add dependencies for later milestones yet.

## 1. Sandbox first

1. Check the Android SDK is installed (`$ANDROID_HOME` or `$ANDROID_SDK_ROOT`, `sdkmanager --list_installed`). If not, follow `docs/setup/claude-code-environment.md`. If `dl.google.com` is blocked and no SDK exists, stop and tell Burak in the PR/chat: the environment needs the setup in that doc. Do not try other download routes.
2. JDK 21 (`java -version`).
3. Gradle wrapper: download the Gradle 9.9.4 distribution from `services.gradle.org` once and run `gradle wrapper --gradle-version 9.9.4` to create `gradlew`, `gradlew.bat`, `gradle/wrapper/*`. Commit them (including `gradle-wrapper.jar`).

## 2. Gradle

- `settings.gradle.kts`: `pluginManagement { includeBuild("build-logic"); repositories { google { content filters for com.android/com.google/androidx }, mavenCentral(), gradlePluginPortal() } }`, `dependencyResolutionManagement { repositoriesMode = FAIL_ON_PROJECT_REPOS; repositories { google(); mavenCentral() } }` (same pattern as phone-webcam), `rootProject.name = "flove"`, include all modules.
- `gradle.properties`: `org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8`, `org.gradle.caching=true`, `org.gradle.parallel=true`, `org.gradle.configuration-cache=true` (drop it if a plugin breaks it; record why), `android.nonTransitiveRClass=true`, `kotlin.code.style=official`.
- `gradle/libs.versions.toml`. Baseline versions known to work in phone-webcam (December 2026): AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.12.00, core-ktx 1.19.1, activity-compose 1.13.0, lifecycle 2.11.1, coroutines 1.11.0. Add for M00: Navigation 3 (`androidx.navigation3:navigation3-runtime` and `-ui`, plus `androidx.lifecycle:lifecycle-viewmodel-navigation3`), Hilt + KSP, kotlinx-serialization, AppCompat (per-app locales), core-splashscreen, JUnit 4, Robolectric, Roborazzi (+ compose and junit-rule artifacts), Turbine, coroutines-test, compose ui-test-junit4/manifest, Spotless, detekt. For each, use the **newest stable** version that resolves from `maven.google.com`/Maven Central; check with a build, never guess. Record the chosen versions in `docs/progress/decisions.md`.
- AGP 9 has built-in Kotlin support: do not apply `org.jetbrains.kotlin.android`; apply `org.jetbrains.kotlin.plugin.compose` for Compose modules (as phone-webcam does). If a plugin (Hilt, KSP) needs adjustment for AGP 9, follow its current docs.
- `build-logic/convention` (included build) with plugins:
  - `flove.android.application`: compileSdk 37 (minor 1, like phone-webcam: `compileSdk { version = release(37) { minorApiLevel = 1 } }`), minSdk 26, targetSdk 36, Java 17 bytecode, Compose on, lint config.
  - `flove.android.library`: same SDK levels, `namespace` from the module path (`com.hypergrapher.flove.core.designsystem`).
  - `flove.android.feature`: library + compose + hilt + common dependencies (core:ui, core:designsystem, core:model, lifecycle, navigation3).
  - `flove.android.compose`, `flove.hilt`, `flove.screenshot` (Roborazzi + Robolectric test setup, `unitTests.isIncludeAndroidResources = true`).
  - `flove.jvm.library` for pure Kotlin modules (`core:model`, `core:common`).
- Root `build.gradle.kts`: Spotless (ktlint for `*.kt`/`*.kts`, trailing whitespace and EOL for `*.md`, `*.xml`), detekt with `config/detekt/detekt.yml` (start from defaults, `buildUponDefaultConfig = true`, Compose-friendly tweaks: allow `@Composable` function names in PascalCase, `LongParameterList` for composables ≥ 12), and the aggregate task:

```kotlin
tasks.register("ciCheck") {
    group = "verification"
    dependsOn("spotlessCheck", "detekt")
    // plus, from every subproject that has them:
    // lintRelease (app only), testDebugUnitTest (android modules) / test (jvm modules), verifyRoborazziDebug
}
```

  Wire the subproject tasks with `subprojects { plugins.withId(...) { rootProject.tasks.named("ciCheck") { dependsOn(...) } } }` or by name lookups after evaluation. `ciCheck` must work with `--configuration-cache`.

## 3. Modules created now

```
app
core/common      (jvm)   Outcome, FloveError, dispatchers qualifiers, Clock interface
core/model       (jvm)   NavKeys (@Serializable), ActivityType enum (names only for now)
core/designsystem        FloveTheme with real colour tokens (full set from 03 §2), font placeholder = default sans, minimal FloveTabBar
core/ui                  shared composable helpers (empty except a Placeholder screen)
core/testing             screenshot helper captureScreen(...), device qualifiers, fixed clock
feature/home, feature/explore, feature/feed, feature/memories, feature/us
                         each: a placeholder screen ("Home is coming soon") + its NavKey entry
```

Other modules from `01-architecture.md` are added by the milestone that needs them.

## 4. App

- Package / namespace / applicationId: `com.hypergrapher.flove`.
- `FloveApplication` (`@HiltAndroidApp`), `MainActivity` (`@AndroidEntryPoint`, `enableEdgeToEdge()`, `installSplashScreen()`, `setContent { FloveTheme { FloveApp() } }`).
- `FloveApp`: Navigation 3 `NavDisplay` with a `MainShell` that holds 5 tab back stacks and the floating tab bar (Home, Explore, Feed, Memories, Us; Lucide icons may be approximated with Material icons **only** in M00 and replaced in M01 — note in decisions). Tapping the active tab pops to root. System back on a tab root other than Home goes to Home; on Home it exits.
- Theme: window background `#0B0A10`, light status/nav bar icons, splash background `#0B0A10` with the heart icon.
- Signing and versions exactly as phone-webcam's `app/build.gradle.kts` (env vars `ANDROID_KEYSTORE_FILE`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`; `versionCode = GITHUB_RUN_NUMBER or 1`; `versionName = APP_VERSION_NAME or "0.0-local"`). Release: `isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-rules.pro` with rules for kotlinx-serialization and Hilt as needed.
- `BuildConfig` fields (String, default empty) read from env var or `local.properties`: `SUPABASE_URL` (`FLOVE_SUPABASE_URL`), `SUPABASE_PUBLISHABLE_KEY`, `GOOGLE_WEB_CLIENT_ID`, `MAPS_API_KEY` (as manifest placeholder `MAPS_API_KEY`, default empty). Unused until later milestones, but wired now so CI never changes. (M20 removes `MAPS_API_KEY` again: the map needs no key, D-268.)
- Google services plugin: **not** applied in M00. M07 adds it, applied only when `app/google-services.json` exists.
- App icon: adaptive icon from `art/source/flove-app-icon.png`: foreground = the heart cut from the source on a transparent 108 dp canvas (keep it inside the 66 dp safe zone), background = vector drawable with the `warm` gradient (`#FF9A76 → #E8457A → #B83C9E`, 135°), monochrome = white heart vector. Generate legacy `mipmap-*/ic_launcher.png` and `ic_launcher_round.png` (API 26 still uses adaptive; legacy are a fallback) with a small script in `tools/icons/` (Python + Pillow if available; otherwise commit generated files and note how they were made). Look at the result with the Read tool at 48, 96 and 192 px.
- Strings: `app_name` "Flove" (not translated), tab labels and placeholder texts in `values/strings.xml` and `values-de/strings.xml` (Home/Start, Explore/Entdecken, Feed/Feed, Memories/Erinnerungen, Us/Wir).
- Per-app language: `res/xml/locales_config.xml` (`en`, `de`), `android:localeConfig`, AppCompat `AppLocalesMetadataHolderService` with `autoStoreLocales=true` so `setApplicationLocales` works on API 26–32. No in-app switch yet (M17); follows the system language.
- `.gitignore`: build dirs, `.gradle`, `local.properties`, `*.jks`, `*.keystore`, `app/google-services.json`, `.idea` (except shared code style), `supabase/.temp`, `.env*`.
- `.editorconfig` for ktlint (Compose function naming allowed).

## 5. Tests

- `StringResourcesTest` (JVM, in `core/testing` or a `:tools:string-check` module run by `ciCheck`): every module's `values` vs `values-de` keys match, placeholders match, no German string identical to the English one longer than 3 words (allow-list).
- Screenshot tests: `MainShellScreenshotTest` for each of the 5 tabs selected, in `modern-en` and `small-de` (10 images). Goldens committed under `app/screenshots/` (configure Roborazzi `outputDir`).
- One ViewModel-free unit test for the tab back stack logic (pop to root, back to Home).

## 6. Docs to update

- `docs/progress/PROGRESS.md`: M00 status and chosen versions summary.
- `docs/progress/decisions.md`: versions, any plugin workaround, icon approach.

## Acceptance criteria

- `./gradlew ciCheck` and `./gradlew :app:assembleRelease` (signed via env vars locally if Burak gave none: debug-signed is fine locally) pass in the sandbox.
- The PR gets the CI comment and a `dev-pr-N` pre-release with `Flove-dev-pr-N.apk`.
- The APK installs on Android 8.0 and starts to the 5-tab shell; the icon looks right on the launcher (adaptive and legacy shapes).
- Switching the phone language to German shows German tab labels.
- Screenshots exist and were reviewed.

## Phone test script

Burak (S7 Edge, Android 8.0):
1. Open the PR's comment on the phone, tap the dev APK link, download and install (allow installs from the browser once).
2. Launcher: the Flove icon is a heart on a warm peach-rose gradient, not cut off.
3. Open the app: dark splash with the heart, then the Home placeholder and a floating tab bar with 5 tabs.
4. Tap each tab; tap Home twice; press Back on Explore → goes to Home; Back on Home → app closes.
5. Settings → General management → Language → Deutsch: reopen Flove, the tabs read Start, Entdecken, Feed, Erinnerungen, Wir.
Girlfriend (newer phone): steps 1–4, check the tab bar sits above the gesture bar and nothing is hidden behind the status bar.

## Setup by Burak

Before this milestone: the keystore secrets and the Claude Code environment (see `docs/setup/before-you-start.md`, sections A and B). Without keystore secrets, CI still publishes a debug-signed APK.

## Notes

- If Robolectric does not yet support compileSdk 37 or targetSdk 36 for screenshots, run screenshot tests with `@Config(sdk = [<newest supported>])`; record it.
- Keep `Application.onCreate` empty of heavy work from day one.
