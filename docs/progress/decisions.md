# Decisions

Every choice that isn't obvious from the design docs, and every deviation from them, gets a row here with the reason. Newest at the bottom. Claude Code adds rows in its milestone PRs (`D-NN`, next free number); Burak can add or overrule any row.

Format:

```
### D-NN: Short title (MNN, YYYY-MM-DD)
Decision: what we do.
Why: the reason, in a sentence or two.
Instead of: what the docs said or what else was considered.
```

## Planning decisions (2026-12-16, agreed with Burak)

### D-01: Native Android rebuild, fresh start
Decision: Kotlin + Jetpack Compose, Android only. No code or data is migrated from the old React Native/Expo/Convex app (`flove-convex-app`); it is only a reference for ideas and content.
Why: Expo builds took 30+ minutes and Convex has no Kotlin client; a native app is faster to build in CI and runs better on old phones.

### D-02: Supabase backend, Firebase only for push
Decision: Supabase (auth, Postgres with RLS, realtime, storage, Edge Functions, pg_cron) and Firebase Cloud Messaging for push only.
Why: one backend with SQL, row-level security and a Kotlin client; FCM is the only reliable push on Android.

### D-03: Sign-in with email codes and Google
Decision: email + password verified with a 6-digit code, and Google via Credential Manager. No magic links, no other providers.
Why: codes work without deep-link setup; Google is what both testers use.

### D-04: App id and signing
Decision: `com.hypergrapher.flove`; release keystore in GitHub secrets like phone-webcam; every PR publishes a signed dev APK as a GitHub pre-release.

### D-05: Billing is the last milestone
Decision: Google Play Billing is M23, after release preparation. Until then, tester accounts (`profiles.is_tester`, set by Burak in SQL) switch premium on for their couple to test everything.
Why: Burak and his girlfriend test the full app, premium included, long before Play is involved.

### D-06: Languages English and German
Decision: English and German from M00 (German in du-form). Turkish later; adding a language is one `values-xx/strings.xml`, content files and the locale list (see `docs/design/08-i18n.md`).

### D-07: Dark theme only
Decision: one dark theme, lively and playful but not childish, tokens from the mockups (`docs/mockups/assets/css/flove.css`).

### D-08: Live location and places stay, simplified
Decision: premium, opt-in by both partners, can be paused or stopped any time; geofences limited to a few saved places (see `docs/design/06-location.md`).

### D-09: Activity tab becomes the partner Feed
Decision: chronological feed of everything the partner did, filters (Needs you, Unread, by type), floating date pill while scrolling (see `docs/design/05-feed.md`).

### D-10: Minimum Android 8.0
Decision: minSdk 26 so Burak's Galaxy S7 Edge works; design for modern phones (≈411 × 891 dp) and adapt to 360 × 640 dp.

## M00 decisions (2026-12-16)

### D-11: Versions chosen for M00 (M00, 2026-12-16)
Decision: Gradle 9.9.4, AGP 9.5.3, Kotlin 2.4.21, KSP 2.3.15, Compose BOM 2026.12.00, core-ktx 1.20.0, activity-compose 1.13.0, lifecycle 2.11.1, coroutines 1.11.0, kotlinx-serialization 1.13.0, Navigation 3 1.2.2, AppCompat 1.8.0, core-splashscreen 1.2.0, Hilt 2.61, hilt-navigation-compose 1.4.0, Robolectric 4.18.1, Roborazzi 1.82.0, Turbine 1.2.1, Spotless 8.12.0 (ktlint 1.8.0), detekt 1.23.8, material-icons-extended 1.7.8.
Why: newest stable on Google Maven / Maven Central / Gradle plugin portal on 2026-12-16. Kotlin 2.5.0 exists but 2.4.21 is the baseline known to work with AGP 9.5.3.
Instead of: detekt 2.x, which is still alpha.

### D-12: Icons are Material approximations in M00 (M00, 2026-12-16)
Decision: tab icons come from `material-icons-extended` through `FloveIcons` in `core:designsystem`; M01 replaces them with Lucide vectors and removes the dependency.
Why: the plan allows it for M00 only.

### D-13: App icon cut from the source with a fitted silhouette (M00, 2026-12-16)
Decision: `tools/icons/make_icons.py` cuts the heart out of `art/source/flove-app-icon.png` with a hand-fitted Bezier silhouette (the source has a soft shadow, so a colour-key cut is ragged), puts it on a transparent 108 dp canvas (heart 58 dp wide, inside the safe zone), and writes the `warm` gradient background, a white monochrome heart vector and the legacy mipmaps. Splash uses the same foreground.
Why: reproducible, needs only Pillow and NumPy.

### D-14: AppCompatActivity as the host activity (M00, 2026-12-16)
Decision: `MainActivity` extends `AppCompatActivity` with an AppCompat post-splash theme.
Why: `AppCompatDelegate.setApplicationLocales` (language switch in M16) only works on API 26-32 with an AppCompat activity.

### D-15: String check is a unit test in `core:testing` (M00, 2026-12-16)
Decision: `StringResourcesTest` lives in `core:testing`; the `stringResourcesCheck` task runs it and `ciCheck` includes it through `core:testing:testDebugUnitTest`. Its inputs are every module's `strings.xml`, so Gradle reruns it when strings change.
Why: no extra module needed.

### D-16: Maven Central mirror used locally in the sandbox (M00, 2026-12-16)
Decision: Maven Central rate-limited the sandbox (HTTP 429, `retry-after` about 18 h), so locally I resolved through Google's mirror `maven-central.storage.googleapis.com/maven2` with an init script in `~/.gradle/init.d` (not in the repo). The project's repositories are unchanged and CI uses Maven Central. Burak agreed to the mirror.
Why: Maven coordinates are immutable, so the artifacts are identical; this unblocked Robolectric and recording the goldens.

### D-17: Tab labels shrink to fit (M00, 2026-12-16)
Decision: `FloveTabBar` labels use `BasicText` with `autoSize` (down to 8 sp) instead of ellipsis.
Why: the `small_de` screenshot showed "Erinnerungen" cut to "Erinnerung…" at 360 dp.

### D-18: Tokens stay in the base package; ActivityType styling is extension properties (M01, 2026-12-16)
Decision: tokens live in `com.hypergrapher.flove.core.designsystem` (no `theme/` sub-package), so M00 imports keep working. `ActivityType` stays in `core:model` (pure JVM, used by NavKeys and data); `core:designsystem` adds `ActivityType.color` and `ActivityType.icon` extension properties instead of moving the enum.
Why: `core:model` must not depend on Compose; the plan's "move the enum" would break that.

### D-19: GlassSurface has no real backdrop blur (M01, 2026-12-16)
Decision: Compose cannot blur what is drawn behind a composable (`Modifier.blur` blurs the content itself). `GlassSurface`, the top bar and the tab bar use a translucent `surface` (92% on API 26 to 30, 78% on API 31+) with the white 12% border on all versions. The API is the same everywhere.
Why: a real backdrop blur needs capturing the background layer, which is costly and fragile on a Galaxy S7 Edge class device. Revisit in M18 if the look needs it.

### D-20: Plus Jakarta Sans as static instances made with fontTools (M01, 2026-12-16)
Decision: `google/fonts` only ships the variable font `PlusJakartaSans[wght].ttf`. I cut the five weights (400, 500, 600, 700, 800) into static TTFs with `fontTools.varLib.instancer` and bundled them as `res/font/plus_jakarta_sans_<weight>.ttf`. The OFL text is in `core/designsystem/LICENSES/` (a `.txt` cannot sit in `res/font`).
Why: static instances behave the same on API 26 and avoid variation-font quirks. German umlauts, ß and the Turkish letters render (see the Foundations gallery image).

### D-21: Violet button follows the mockup, not the table (M01, 2026-12-16)
Decision: `FloveButtonVariant.Violet` is violet 16% fill, violet border and light violet text (`.btn-violet` in `flove.css`), not a solid `violet` fill as the design table says. Soft likewise uses the mockup's light rose text. Added tokens `roseText`, `violetText`, `errorSoft`, `fillSoft`, `fillFaint`, `onAccent`, `roseIcon`.
Why: the mockups are the visual reference; a solid violet button fights with the rose primary.

### D-22: Token guard is a Gradle task (M01, 2026-12-16)
Decision: `designTokenCheck` (root `build.gradle.kts`, part of `ciCheck`) scans `feature/*/src/main` for `Color(0x`, `FontWeight(` and `.dp`/`.sp` literals other than 0, 1, 2 dp. A line with `// token-exception: reason` is skipped. `feature/devtools` is exempt.
Why: the simplest rule that needs no detekt plugin; plan task 8 allows it.

### D-23: Debug gallery is a second launcher icon, English-only (M01, 2026-12-16)
Decision: `feature/devtools` is a library the app pulls in with `debugImplementation`. Its `GalleryActivity` has its own launcher icon "Flove Gallery", so a debug APK shows it without code in `app`. Its demo texts are plain English strings (not in `strings.xml`) because it is never in a release build. Gallery screenshots use tall devices (`TallModern`, `TallSmall` in `core:testing`) so each section fits one image.
Why: avoids a debug-only source set and navigation hook in `app`; DevTools proper comes in M06.

### D-24: Lucide icons come from the `lucide-static` npm tarball (M01, 2026-12-16)
Decision: `tools/icons/svg_to_imagevector.py` turns the SVGs used by the mockups into `FloveIcons.kt` (about 100 icons). Raw GitHub downloads were flaky in the sandbox, so I took the SVGs from the `lucide-static` package. Newer Lucide renamed a few icons, so names follow the package (for example `more-vertical` stays as an alias file). `HeartFilled` is hand-made from the same path.
Why: one reproducible source; the ISC licence text is in `core/designsystem/LICENSES/lucide.txt`.
