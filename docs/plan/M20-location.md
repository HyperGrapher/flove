# M20: Location and places

**Goal:** premium location sharing that only works when both partners say yes: live sharing while the app is open, an "On my way" trip mode, and up to 5 places that report arrivals and departures.

**Depends on:** M19. **Branch:** `m20-location`.

**Read first:** `docs/design/06-location.md` (all, §6 for the map), mockups `16-location.html`, `17-map.html`, `02-backend.md` §4.11, decision D-268.

**No keys, no accounts, no cost.** The map is MapLibre Native with OpenFreeMap tiles; location and geofences are Play services. Nothing in this milestone needs a Google Cloud project, a billing account or a secret (D-268).

## Scope

**In:** location tables, RLS, functions, triggers (consent off → delete row), cleanup, `feature/location` (consent screen, map screen, place editor, On my way service), MapLibre map with OpenFreeMap tiles and a dark style, avatar markers, geofencing, boot/update re-registration, permission flows incl. background location only for places, Us tile with consent status, Memories "Places" view (memories with coordinates on a map; set coordinates in the memory editor by picking on the map, optional), feed rows and Needs you for `location_consent_changed`, `place_arrive`/`place_leave` pushes on the `places` channel, remote flag to disable places (`app_config` table).

**Out:** location history, sharing with anyone but the partner, iOS-style "Find my".

## Backend

1. Migration from §4.11 + `app_config(key text pk, value jsonb)` readable by authenticated users.
2. Functions: `set_location_consent(consented, mode)`, `pause_location(paused)`, `report_location(lat, lng, accuracy, battery, expires_at)`, `start_on_my_way()`, `stop_on_my_way()`, `create_place`, `update_place`, `delete_place`, `report_place_event(place_id, kind)`.
3. Trigger: consent off or `is_premium` false → delete `live_locations` for that couple member; premium loss job also clears.
4. Realtime publication: `live_locations`, `location_consent`.
5. pgTAP `130_location.test.sql` per `06-location.md` §9.

## Android

1. Dependencies (version catalog): `com.google.android.gms:play-services-location` (newest stable) and `org.maplibre.gl:android-sdk-opengl` **13.8.1** (or the newest stable 13.x at build time; not the `-globe`, `-pre` or Vulkan builds). No Google Maps SDK, no Maps Compose, no API key.
   - Remove the unused Google Maps key wiring that M00 added: the `com.google.android.geo.API_KEY` `<meta-data>` in `app/src/main/AndroidManifest.xml`, the `MAPS_API_KEY` manifest placeholder and `mapsApiKey` in `app/build.gradle.kts`, and `FLOVE_MAPS_API_KEY` in `.github/workflows/android.yml`. Grep for `MAPS_API_KEY` afterwards: nothing may be left.
   - MapLibre's manifest merges `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`; the app declares them anyway, so nothing changes, but check the merged manifest has no other surprise.
   - Call `MapLibre.getInstance(context)` once (lazily, the first time a map is shown, not in `Application.onCreate`, so app start on the S7 stays fast).
2. Consent screen exactly as the mockup: two avatars with status, lock in the middle opening only when both are green, the promise text, mode explanation, Pause switch, places list.
3. Live mode: foreground-only reporting via `FusedLocationProviderClient` while the app is visible and sharing is active (lifecycle-aware collector).
4. On my way: foreground service (`location` type; Android 14 requires `FOREGROUND_SERVICE_LOCATION` permission declared), persistent notification with Stop, stop conditions.
5. Places: editor (name, radius slider 100–1000 m, pick on map, who it applies to), `GeofencingClient` registration diff, receiver → WorkManager → `report_place_event`, re-register on boot and app update, background permission explainer (Android 10+).
6. Map (`06-location.md` §6): a `MapLibreMap` in an `AndroidView` (`MapView` lifecycle forwarded from the composable's lifecycle, `onDestroy` on dispose), loading the dark style from `res/raw/map_style_dark.json` (OpenFreeMap's `dark` style recoloured to our tokens). Avatar pins as `SymbolLayer` icons made from the avatar composables drawn to bitmaps; place circles as a `FillLayer` + dashed `LineLayer` from a GeoJSON source; the attribution shown as §6 says; status pill and bottom panel (distance, last update, battery, On my way, Nudge, Pause) are Compose on top of the map.
   - The same map component, without live pins, is used for "pick on map" in the place editor and the memory editor, and for the Memories "Places" view.
   - No address search in M20. Picking is by dragging the map under a fixed centre pin, or "Use where I am now". A place's suggested name may come from Android's `Geocoder` (free, no key; may return nothing, then the user types a name). Do not call the public OSM Nominatim API from the app (`06-location.md` §6).
   - If the style or tiles fail to load (offline, server down), the map area shows the placeholder card with "Map unavailable right now" and the rest of the screen still works.
7. Everything stops when consent, premium or pairing ends.

## Strings

All location texts and permission explainers: EN/DE.

## Tests

- Unit: consent state machine, On my way stop conditions, geofence diff, distance formatting (km/m by locale).
- Unit: style JSON in `res/raw` parses, has the attribution, and uses only `tiles.openfreemap.org` URLs (a plain JSON test, no map needed).
- Screenshot: consent screen in 5 states, map panel with a placeholder map (MapLibre needs OpenGL and does not render in Robolectric), place editor, permission explainer. modern-en + small-de.

## Acceptance criteria

- Nothing is shared until both consent; pausing hides my position immediately on the partner's map.
- Places report arrive/leave on both phones (S7 Edge: Android 8 has no separate background permission).
- Turning off premium (test switch) stops sharing on both phones.
- On the S7 Edge the map shows the dark style, pans and zooms smoothly, shows both avatar pins and the attribution, and leaving the map stops its realtime subscription.
- No `MAPS_API_KEY` anywhere in the repo or CI; no step in `docs/setup/` for a maps key.

## Phone test script

1. With test premium on: Us → Location. Burak turns sharing on → girlfriend sees "Burak would like to share locations" in the Feed.
2. Girlfriend turns it on → both see the map with both avatars and "Both sharing".
3. Burak pauses → the girlfriend's map shows "Burak paused" and his pin disappears.
4. Burak taps "On my way" → a persistent notification appears; the girlfriend sees him move; tap Stop.
5. Pan and zoom the map: it stays smooth and dark, the attribution (ⓘ or text) is visible. Add a place "Home" (radius 200 m) → leave and come back (or test with a nearby shop) → the partner gets "left Home" / "arrived at Home".
6. Turn test premium off → sharing stops on both phones.

## Setup by Burak

Nothing. The map needs no key or account (D-268). If an old `MAPS_API_KEY` repository secret exists, it can be deleted; nothing reads it after this milestone.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): consent, start/stop sharing, On my way (canned positions). Live location itself still needs two real phones (`docs/setup/testing-alone.md`). Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M20"), add a pgTAP case, and mention it in the PR.
