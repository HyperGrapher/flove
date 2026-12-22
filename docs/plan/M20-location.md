# M20: Location and places

**Goal:** premium location sharing that only works when both partners say yes: live sharing while the app is open, an "On my way" trip mode, and up to 5 places that report arrivals and departures.

**Depends on:** M19. **Branch:** `m20-location`.

**Read first:** `docs/design/06-location.md` (all), mockups `16-location.html`, `17-map.html`, `02-backend.md` §4.11.

## Scope

**In:** location tables, RLS, functions, triggers (consent off → delete row), cleanup, `feature/location` (consent screen, map screen, place editor, On my way service), Maps SDK with dark style, avatar markers, geofencing, boot/update re-registration, permission flows incl. background location only for places, Us tile with consent status, Memories "Places" view (memories with coordinates on a map; set coordinates in the memory editor by picking on the map, optional), feed rows and Needs you for `location_consent_changed`, `place_arrive`/`place_leave` pushes on the `places` channel, remote flag to disable places (`app_config` table).

**Out:** location history, sharing with anyone but the partner, iOS-style "Find my".

## Backend

1. Migration from §4.11 + `app_config(key text pk, value jsonb)` readable by authenticated users.
2. Functions: `set_location_consent(consented, mode)`, `pause_location(paused)`, `report_location(lat, lng, accuracy, battery, expires_at)`, `start_on_my_way()`, `stop_on_my_way()`, `create_place`, `update_place`, `delete_place`, `report_place_event(place_id, kind)`.
3. Trigger: consent off or `is_premium` false → delete `live_locations` for that couple member; premium loss job also clears.
4. Realtime publication: `live_locations`, `location_consent`.
5. pgTAP `130_location.test.sql` per `06-location.md` §9.

## Android

1. Dependencies: Play services location, Maps Compose; `MAPS_API_KEY` manifest placeholder from BuildConfig/secret; without a key show the map placeholder card.
2. Consent screen exactly as the mockup: two avatars with status, lock in the middle opening only when both are green, the promise text, mode explanation, Pause switch, places list.
3. Live mode: foreground-only reporting via `FusedLocationProviderClient` while the app is visible and sharing is active (lifecycle-aware collector).
4. On my way: foreground service (`location` type; Android 14 requires `FOREGROUND_SERVICE_LOCATION` permission declared), persistent notification with Stop, stop conditions.
5. Places: editor (name, radius slider 100–1000 m, pick on map, who it applies to), `GeofencingClient` registration diff, receiver → WorkManager → `report_place_event`, re-register on boot and app update, background permission explainer (Android 10+).
6. Map: dark style JSON in `res/raw`, avatar markers rendered from composables to bitmaps, place circles, status pill, bottom panel (distance, last update, battery, On my way, Nudge, Pause).
7. Everything stops when consent, premium or pairing ends.

## Strings

All location texts and permission explainers: EN/DE.

## Tests

- Unit: consent state machine, On my way stop conditions, geofence diff, distance formatting (km/m by locale).
- Screenshot: consent screen in 5 states, map panel with a placeholder map, place editor, permission explainer. modern-en + small-de.

## Acceptance criteria

- Nothing is shared until both consent; pausing hides my position immediately on the partner's map.
- Places report arrive/leave on both phones (S7 Edge: Android 8 has no separate background permission).
- Turning off premium (test switch) stops sharing on both phones.

## Phone test script

1. With test premium on: Us → Location. Burak turns sharing on → girlfriend sees "Burak would like to share locations" in the Feed.
2. Girlfriend turns it on → both see the map with both avatars and "Both sharing".
3. Burak pauses → the girlfriend's map shows "Burak paused" and his pin disappears.
4. Burak taps "On my way" → a persistent notification appears; the girlfriend sees him move; tap Stop.
5. Add a place "Home" (radius 200 m) → leave and come back (or test with a nearby shop) → the partner gets "left Home" / "arrived at Home".
6. Turn test premium off → sharing stops on both phones.

## Setup by Burak

Section H of `docs/setup/before-you-start.md`: Google Maps API key restricted to the app.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): consent, start/stop sharing, On my way (canned positions). Live location itself still needs two real phones (`docs/setup/testing-alone.md`). Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M20"), add a pgTAP case, and mention it in the PR.
