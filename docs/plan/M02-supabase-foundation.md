# M02: Supabase foundation

**Goal:** the backend exists (local and on `flove-dev`), with the identity/couple schema, helper functions, RLS and tests; the app has a working, testable data layer (Supabase client, Room, repositories, realtime and sync scaffolding), and shows "Backend not configured" when keys are missing.

**Depends on:** M01. **Branch:** `m02-supabase-foundation`.

**Read first:** `docs/design/01-architecture.md` (§4–7, §9), `02-backend.md` (§1–5, §8), `10-testing.md` §4, `11-ci-cd.md` §6.

## Scope

**In:** `supabase/` project (`supabase init`), config, first migrations: extensions, `private` schema helpers, `profiles`, `couples`, `couple_members`, `pair_invites` (table only; functions in M04), `feed_events` + `feed_reads` tables (no push yet), `couple_today`, `couple_next_day_start`, `is_premium`, RLS, profile-creation trigger, Realtime publication for `feed_events` and `couples`; pgTAP helpers and tests; `supabase.yml` active; Android: `core/network`, `core/database`, `core/datastore`, `core/data` with the session repository, profile repository, Room setup, `SyncDispatcher` skeleton, realtime channel manager skeleton, error mapping; "Backend not configured" screen.

**Out:** auth UI (M03), pairing functions (M04), question tables (M05), push (M07).

## Backend tasks

1. `supabase init`; set `project_id = "flove"` and keep defaults; enable `[auth.email]` confirmations, OTP length 6, OTP expiry 3600 in `config.toml` for local parity (the hosted project's settings are set by Burak in the dashboard, see setup).
2. Migrations (timestamps, one concern each):
   - `..._extensions.sql`: `pgcrypto`, `pg_net`, `pg_cron`, `pgtap` (pgTAP in the `extensions` schema; tests use it), `moddatetime`.
   - `..._private_schema.sql`: `create schema private` with no grants to `anon`/`authenticated`; helper functions from `02-backend.md` §3 (`my_couple_id()`, `partner_id()`, `is_member(couple)`), all `security definer`, `set search_path = ''`, `stable`.
   - `..._identity.sql`: tables and constraints from §4.1, `updated_at` triggers, profile trigger on `auth.users` insert (display_name from `raw_user_meta_data->>'name'` or the email's local part, locale from metadata default `en`, timezone default `UTC`), `revoke update (is_tester) on profiles from authenticated`.
   - `..._couple_day.sql`: `couple_today(couple uuid) returns date` and `couple_next_day_start(couple uuid) returns timestamptz` using `couples.timezone` and `day_start`.
   - `..._premium_columns.sql`: `is_premium(couple uuid)`.
   - `..._feed_tables.sql`: `feed_events`, `feed_reads` with RLS (members read their couple's events; only server functions insert, via a `private.emit(couple, actor, type, subject_type, subject_id, payload, silent)` helper).
   - `..._realtime.sql`: add `feed_events`, `couples` to `supabase_realtime` publication.
3. RLS on every table; policies named `<table>_<action>_<who>`.
4. `supabase/tests/database/000_helpers.test.sql` (helpers as described in `10-testing.md` §4; if pgTAP files cannot define persistent helpers, put them in a migration under a `tests` schema that is only created when `current_setting('app.env', true) = 'local'`, or in `supabase/seed.sql`; choose the simplest that works with `supabase test db` and record it), `001_rls_enabled.test.sql`, `010_identity.test.sql` (profile created on signup; own row readable; partner row readable only with an active couple; `is_tester` not updatable; `couple_today` honours timezone and day start with fixed `now()` via `set local` or parameterized functions).
5. `supabase db lint --level error` clean.

## Android tasks

1. Dependencies: supabase-kt (newest **stable**; check whether 3.x `io.github.jan-tennert.supabase` or a stable 4.x under `io.supabase` exists; do not use alpha), Ktor client engine (OkHttp), kotlinx-serialization, Room (with KSP), DataStore, WorkManager + Hilt-work.
2. `core/network`: `SupabaseModule` (Hilt) creating the client from `BuildConfig` (`Auth` with Android-friendly session storage, `Postgrest`, `Realtime`, `Storage`, `Functions`). `SupabaseDataSource` interfaces per area (thin, mockable). `isConfigured` flag when URL or key is empty.
3. Error mapping: `FloveError` from PostgREST errors, `FLOVE:` codes, network errors (`Outcome` wrapper with `runCatchingFlove {}` helper). Unit tests for each code.
4. `core/database`: `FloveDatabase` (Room) with `ProfileEntity`, `CoupleEntity`, `FeedEventEntity`; migrations from version 1 on (exportSchema = true, schemas committed under `core/database/schemas/`); destructive fallback **not** allowed.
5. `core/datastore`: user preferences (feed filters later, last seen version, local flags).
6. `core/data`: `SessionRepository` (session state flow: Unknown, SignedOut, SignedIn(userId)), `ProfileRepository`, `CoupleRepository` (my couple, partner profile), `SyncDispatcher` (map of event type → refresh actions; empty now), `RealtimeManager` (opens the couple channel when signed in and paired and app in foreground via `ProcessLifecycleOwner`; closes otherwise; reconnect with backoff).
7. App start routing (`01-architecture.md` §5): Unknown → splash kept on screen; SignedOut → a temporary "Sign in coming in M03" screen; configured = false → `BackendNotConfiguredScreen` (shows which values are missing, no secrets).
8. Fakes in `core/testing`: `FakeSupabaseDataSource`s, in-memory Room builder, `TestClock`.

## Tests

- pgTAP files above pass locally (`supabase test db`) and in CI.
- Unit: error mapping, `SessionRepository` state transitions, `RealtimeManager` open/close rules (with a fake lifecycle), Room DAO tests on Robolectric.
- Screenshot: `BackendNotConfigured` (modern-en, small-de).

## Acceptance criteria

- `supabase.yml` runs: test job green; deploy job applies migrations to `flove-dev` (once Burak added the secrets).
- An APK built **with** the secrets starts to the temporary signed-out screen; built **without**, it shows "Backend not configured".
- No service-role key anywhere in the app or repo.

## Phone test script

1. Install the dev APK: you see the temporary "Sign-in comes next" screen (not "Backend not configured"). If you see "Backend not configured", the GitHub secrets `SUPABASE_URL` / `SUPABASE_PUBLISHABLE_KEY` are missing.
2. In the Supabase dashboard of flove-dev → Table Editor: tables `profiles`, `couples`, `couple_members`, `pair_invites`, `feed_events` exist, each with RLS enabled.

## Setup by Burak

Section C of `docs/setup/before-you-start.md`: create the `flove-dev` Supabase project and add five GitHub secrets.
