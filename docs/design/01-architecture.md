# Architecture

## 1. Stack

Pin every version in `gradle/libs.versions.toml`. Before adding a library, check its newest **stable** release (Maven Central / Google Maven release notes). The phone-webcam repo builds today with this baseline, so start from it:

| Piece | Choice | Notes |
|---|---|---|
| Build | Gradle 9.9.x wrapper, AGP 9.5.x, Kotlin 2.4.x, KSP | Version catalog + `build-logic` convention plugins. AGP 9 has built-in Kotlin support; do not apply `org.jetbrains.kotlin.android` if AGP says it is not needed. |
| JDK | 21 (toolchain) | The Claude Code cloud sandbox ships OpenJDK 21; CI uses Temurin 21 to match. |
| UI | Jetpack Compose (BOM 2026.12.x), Material 3 | Our own dark theme only (`core/designsystem`). |
| Navigation | Navigation 3 (`androidx.navigation3`) | Typed `NavKey` destinations, back stack owned by the app. |
| DI | Hilt (KSP) | One `@HiltAndroidApp`, `@HiltViewModel` per screen. |
| Async | Coroutines + Flow | `StateFlow<UiState>` per screen. |
| Serialization | kotlinx.serialization | For Supabase rows, nav keys, push payloads. |
| Backend client | supabase-kt: auth, postgrest, realtime, storage, functions | Use the newest non-alpha release. As of Dec 2026, 3.x is stable under group `io.github.jan-tennert.supabase`; 4.0 moves to group/package `io.supabase` and was in alpha on Dec 1, 2026. If 4.0.0 stable exists when M02 runs, use it. Record the choice in `decisions.md`. |
| HTTP engine | Ktor client (OkHttp engine) | Required by supabase-kt. |
| Local cache | Room (KSP) | Source of truth for screens; refreshed from Supabase. |
| Settings | DataStore (Preferences) | Language, onboarding step, last-seen markers, dev flags. |
| Background | WorkManager | Push-triggered sync, widget refresh, uploads, geofence reports. |
| Images | Coil 3 | Signed Supabase Storage URLs, cache key = storage path. |
| Google sign-in | Credential Manager + `googleid` | Sign in with the Google ID token through Supabase (`signInWith(IDToken)`). |
| Push | Firebase Cloud Messaging (`firebase-messaging` via BoM) | No Analytics, no Crashlytics, no other Firebase product. |
| Widgets | Glance (AppWidget) | M18. |
| Maps | MapLibre Native Android (OpenGL build) + OpenFreeMap tiles; Play services location and geofencing | M20, premium location only. No API key (D-268). |
| Billing | Google Play Billing Library | M24, last. |
| Lint / format | Spotless + ktlint, detekt, Android lint | All run in CI. |
| Tests | JUnit 4/5, kotlinx-coroutines-test, Turbine, Robolectric, Roborazzi, Room in-memory, MockK only where a fake is impractical | See `10-testing.md`. |

Do **not** add: Firebase Analytics/Crashlytics, RxJava, Accompanist (deprecated pieces), any iOS or multiplatform plugin, any library that requires minSdk above 26.

## 2. Modules

```
flove/
├─ app/                      MainActivity, Nav3 host, Hilt application, deep links, FCM service registration
├─ build-logic/convention/   flove.android.application, flove.android.library, flove.android.compose,
│                            flove.android.feature, flove.hilt, flove.room, flove.jvm.library, flove.roborazzi
├─ core/
│  ├─ common/                Dispatchers, Outcome type, Clock, CoupleDay helpers, logging
│  ├─ model/                 Plain Kotlin domain models (no Android)
│  ├─ designsystem/          Theme, tokens, typography, components, icons, art drawables, previews
│  ├─ ui/                    Shared feature-level composables (avatars pair, partner status line, empty states, locked strip)
│  ├─ network/               SupabaseClient provider, RPC wrappers, DTOs, error mapping
│  ├─ database/              Room database, entities, DAOs, migrations
│  ├─ datastore/             DataStore preferences
│  ├─ data/                  Repositories (Room + network), SyncDispatcher, realtime subscription
│  ├─ notifications/         FCM service, channels, notification builders, deep link mapping
│  ├─ map/                   The one map (MapLibre + OpenFreeMap), pins, picker (M20)
│  ├─ location/              Position of the phone, trip service, geofences (M20)
│  ├─ spotify/               Spotify's App Remote kit, Spotify is the player (M21B)
│  ├─ premium/               Entitlements repository, PremiumGate composable, paywall entry
│  └─ testing/               Fakes, test rules, Roborazzi helpers, device configs, sample data
├─ feature/
│  ├─ auth/                  Welcome, sign in, sign up, verify code, reset password
│  ├─ onboarding/            4-step setup + pairing
│  ├─ home/                  Home tab
│  ├─ questions/             Today's questions, reveal, threads, history
│  ├─ rituals/               Tonight's ritual, moods, appreciations, thinking-of-you
│  ├─ feed/                  Partner feed tab
│  ├─ explore/               Explore tab, game type page, history, What we've learned; M16: check-in, date ideas, cup, bucket list, repair guide
│  ├─ games/                 The round: intro, play shell, inputs per prompt kind, waiting, reveal, results (13-explore-games.md)
│  ├─ memories/              Memories tab, memory detail, editor
│  ├─ letters/               Open When letters
│  ├─ calendar/              Shared calendar
│  ├─ us/                    Us tab, streak, appreciation jar
│  ├─ location/              Consent, map, places (premium)
│  ├─ music/                 Share sheet, Our songs, song page, search, Settings → Music, Listen together (M21A to M21C, M21F, M21G)
│  ├─ songgames/             Hum it (M21D), Guess the song (M21E)
│  ├─ premium/               Paywall screen (billing in M24)
│  ├─ settings/              Settings, profile edit, notifications, account
│  └─ devtools/              Tester-only tools (premium switch, component gallery, diagnostics)
├─ widget/                   Glance widgets (M18)
├─ supabase/                 config.toml, migrations/, functions/, tests/, seed.sql
├─ content/                  Question and game content (EN/DE source files) + build script
├─ art/                      Source illustrations (not shipped directly)
└─ docs/                     This documentation
```

Create modules only in the milestone that first needs them. Rules:

- `feature/*` modules depend on `core/*` only, never on each other. Cross-feature navigation goes through `NavKey`s defined in `core/model` (package `com.hypergrapher.flove.core.model.nav`) and wired in `app`.
- `core/model` and `core/common` are pure Kotlin/JVM where possible (fast tests, no Robolectric).
- Packages: `com.hypergrapher.flove.<module path with dots>`, e.g. `com.hypergrapher.flove.feature.questions`.

## 3. Layers inside a feature

```
UI (Compose screen, stateless)  ←  UiState  ←  ViewModel  →  Repository (core/data)  →  Room DAO / Supabase RPC
         events  ──────────────────────────────→
```

- **Screen**: `FooRoute(viewModel)` collects state and passes it to a stateless `FooScreen(state, onEvent)`. Only `FooScreen` gets previews and screenshot tests.
- **ViewModel**: exposes `val state: StateFlow<FooUiState>` and `fun onEvent(e: FooEvent)`. One-off effects (navigate, show toast) go through a `Channel<FooEffect>` collected with `LaunchedEffect`.
- **UiState**: an immutable data class; loading, content, empty and error are explicit.
- **Repository**: the only place that talks to Room or Supabase. Exposes `Flow`s from Room and `suspend` functions for writes and refreshes.
- **Use cases** only where logic is shared between features (for example `ObserveCoupleDay`, `ObservePartnerStatus`).

## 4. Data flow

### 4.1 Reads: Room is the screen's truth

1. A screen observes a Room `Flow`.
2. On screen start (and on pull-to-refresh) the repository calls an RPC or a select and writes the result into Room.
3. Realtime and push only **signal** that something changed; the repository then refetches the affected rows. Never trust a realtime payload as the full truth (row-level security can hide columns, and payloads can be partial).

### 4.2 The change signal: `feed_events`

Every server-side change the partner should notice writes one row to `feed_events` (see `02-backend.md` and `05-feed.md`). Some rows are `silent` (they refresh data but do not show in the feed, for example a thread read marker).

The app keeps **one Realtime channel per couple** while in the foreground:

- `postgres_changes` INSERT on `feed_events` filtered by `couple_id`
- `postgres_changes` INSERT on `thread_messages` filtered by `couple_id` (live chat)
- `postgres_changes` UPDATE on `couples` filtered by `id` (premium, settings, location consent)
- `live_locations` changes only while the map screen is open (M20)

`SyncDispatcher` (in `core/data`) maps each event `type` to the repositories that must refresh. In the background, an FCM data message carries the same `type`, and a WorkManager job runs the same dispatcher.

### 4.3 Writes: server functions first

- Anything with a rule (reveal, limits, pairing, streak, letter sealing, premium checks, day keys) is a **Postgres function called by RPC**. Clients never compute "today", streaks or reveal state.
- Plain owner-only edits (profile name, a memory side, an event title) may use PostgREST insert/update directly, protected by RLS.
- The repository applies an **optimistic update** to Room, calls the server, then replaces the optimistic row with the server response, or rolls back and returns an error.
- No offline write queue in v1. If the network is down, show the error with Retry. (Exceptions: photo uploads and geofence reports run as WorkManager jobs with retry.)

### 4.4 Couple day

`couples.timezone` (IANA id, default from the creator's device) and `couples.day_start` (minutes after midnight, default 0) define the shared day. The server function `couple_today(couple_id)` returns the current day key (`date`). The app gets it with every Home refresh and shows "New questions in 3 h 19 m" from `couple_next_day_start(couple_id)`. `java.time` is available on API 26; no desugaring needed.

## 5. Session and app start

1. `MainActivity` shows the splash (SplashScreen API) while `AppStartViewModel` resolves: signed in? profile complete? paired?
2. Route: `Welcome` → (`Onboarding(step)` | `Pairing`) → `MainTabs`.
3. Signing out clears Room, DataStore user keys, FCM token row, and returns to `Welcome` **without** the intro pager restarting from slide 1.
4. Deep links: `flove://invite/{code}` (pairing), `flove://open/{type}/{id}` (from notifications), and the https invite link later (M23).
5. Going to the background never changes the route; `Initializing` after the first session is the same session. The session status flips to `Initializing` when the app stops and reloads when it starts again; the app keeps the last known state (only the first, cold-start `Unknown` passes), keeps `MainTabs` when the route would drop to `Loading`, and lets network calls wait for the reloaded session (D-171).

## 6. Error handling and logging

- `core/common` defines `sealed interface Outcome<out T> { Success, Failure(error: FloveError) }` and `FloveError` (Network, Unauthorized, NotPaired, PremiumRequired, LimitReached(kind), Validation(field), Conflict, Unknown).
- `core/network` maps Supabase/PostgREST errors to `FloveError`. SQL functions raise errors with a stable code in the message (`'FLOVE:LIMIT_REACHED:appreciations'`), parsed by one mapper.
- Every `FloveError` has a user-facing string in both languages.
- Logging through a tiny `Log` wrapper; no third-party crash reporter. The tester devtools screen can copy recent logs (ring buffer, no personal content).

## 7. Images and storage

- One private bucket `couple-media` (from M21D also `couple-audio` for hums, `14-music.md` §6.2). Paths: `{couple_id}/{kind}/{uuid}.webp` (kinds: `avatars`, `memories`, `letters`).
- Before upload: decode with downsampling, max 2048 px long edge (avatars 512), WebP quality 80, strip EXIF (removes GPS).
- Display through Coil with a signed URL (1 hour) and a stable cache key (the path), so the image cache survives URL changes.

## 8. Performance and old devices

- Galaxy S7 Edge (Android 8.0, 4 GB RAM) is the floor. Keep cold start under 2 seconds there: lazy Hilt bindings, no heavy work in `Application.onCreate`, baseline profile added in M22.
- `Modifier.blur` and `RenderEffect` work only on API 31+. Every blur in the design has a fallback for API 26 to 30 (a translucent scrim plus a subtle noise or gradient). See `03-design-system.md`.
- Avoid animated `Brush` recompositions in long lists; feed rows are cheap and stable (`@Immutable` models, `key` on every lazy item).
- R8 full mode on release builds; `isShrinkResources = true`.

## 9. Security rules for the client

- The publishable (anon) key is the only Supabase key in the app. Never ship the service role key or any secret key.
- Secrets reach the build through environment variables (CI) or `local.properties` (sandbox), never committed. Missing values must not break the build: they become empty strings and the app shows a "backend not configured" screen.
- No personal data in logs.
