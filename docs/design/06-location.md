# Location sharing and places

Mockups: `16-location.html` (consent) and `17-map.html` (map and places). Built in **M20**, premium only. Burak asked to keep live location and geofences, but only when **both** partners switch it on, and simplified where needed. This is that simplified version.

## 1. Promise (shown on the Location screen, in plain words)

- Nothing is shared until both of you say yes.
- You both always see whether sharing is on.
- Pause any time, no reason asked. Deniz sees "Paused", never why.
- Flove keeps only your latest position, no history. Places only record arrivals and departures.
- Stop sharing and your position is deleted at once.

## 2. Consent model

- `location_consent` row per user per couple: `consented`, `mode`, `paused`.
- Sharing is **active** only when: both `consented`, neither `paused`, and `is_premium(couple)`. RLS on `live_locations` enforces this, so a partner's position is unreadable otherwise even if the app is wrong.
- Turning consent on while the partner has not: shows "Waiting for Deniz" and emits `location_consent_changed` (a "Needs you" item for the partner: "Deniz would like to share locations").
- Turning consent off, pausing or losing premium: the server deletes my `live_locations` row (trigger) and the app stops all location work. The yes itself stays when premium ends, so sharing goes on when it is back (D-270).
- Consent status is visible to both on the Location screen, the Us tile, and the map pill.

## 3. Modes (simplified)

1. **While we're both sharing** (`live`): the app reports my position **only while the app is in the foreground** (map or app open), every 60 s or 100 m. No background tracking. This avoids `ACCESS_BACKGROUND_LOCATION` for live sharing.
2. **On my way** (`on_my_way`): a one-trip mode started from the map ("On my way to Deniz, for up to 2 hours"). Runs a **foreground service** (`foregroundServiceType="location"`, persistent notification "Sharing your trip with Deniz · Stop") reporting every 60 s / 150 m, stopping when I arrive within 150 m of the partner, after 2 h, or when I tap Stop. `expires_at` is set so the server hides the row afterwards even if the phone dies. A live position expires after 24 h (D-269). The service is not restarted by the system; opening Flove goes on with a trip that still runs.

## 4. Places (the old geofences)

- Up to 5 places per couple (home, work, gym...), each with a name, centre, radius 100–1000 m (default 200), and who it applies to.
- Uses the Play services **Geofencing API** registered on each phone for the places that apply to that user. Transitions (enter/exit, `loiteringDelay` 2 min to avoid flapping) trigger a `BroadcastReceiver` that enqueues a WorkManager job calling `report_place_event`.
- Geofencing needs `ACCESS_BACKGROUND_LOCATION` on Android 10+. Ask for it **only** when the user adds or enables their first place, with an explanation screen first ("To tell Deniz when you arrive at Home, Android needs 'Allow all the time'"). Android 8 and 9 (the S7 Edge) do not have a separate background permission; fine location covers it.
- Re-register geofences after reboot (`BOOT_COMPLETED` receiver), app update, and when places change (realtime/FCM signal).
- Events only, no positions: "Deniz arrived at Home", "Deniz left Work". Place events respect quiet hours like any push.

## 5. Permissions flow

1. Location screen explains, then asks `ACCESS_FINE_LOCATION` (+ coarse) only when the user taps "Share my location".
2. "Approximate only" chosen: still works for live mode with a note that the pin is rough; places need precise location.
3. Background location only for places (see above), through the system settings page on Android 11+.
4. Notification permission (Android 13+) is asked earlier in M07; the On-my-way foreground service needs it to show its notification.
5. Denied twice: show a card with "Open settings".

## 6. Map screen

- **MapLibre Native for Android** (`org.maplibre.gl:android-sdk-opengl`, 13.8.x, open source, BSD-2; minSdk 23) with vector tiles from **OpenFreeMap** (free, no key, no account, no request limit for map views, commercial use allowed). No Google Maps SDK and no Maps API key (decision D-268).
  - Use the **OpenGL ES** build, not the default `android-sdk` artifact, which is Vulkan-only. The S7 Edge's GPU runs OpenGL ES 3.x well; its Android 8 Vulkan drivers are old and Vulkan is the riskier choice there.
  - **Style:** start from OpenFreeMap's `dark` style (`https://tiles.openfreemap.org/styles/dark`, based on Dark Matter), save it as `res/raw/map_style_dark.json` and recolour it to the tokens: `bg` (#0B0A10) for land, `card` (#1C1A26) for water, `card2` (#25222F) for roads, `text3` (#8F8CA0) for labels, fewer labels and POIs. Keep its `sources`, `glyphs` and `sprite` URLs exactly as downloaded (all on `tiles.openfreemap.org`). Load it with `Style.Builder().fromJson(...)`. This keeps the look of mockup `17-map.html`.
  - **Attribution (required by the OpenStreetMap and OpenMapTiles licences):** "© OpenMapTiles © OpenStreetMap contributors" must stay visible on every map. MapLibre's ⓘ button (opens the full credits) stays, moved above the panel, and the app writes the line itself next to it, so it is readable without a tap. Keep MapLibre's logo off (allowed) to keep the map calm. OpenFreeMap's own credit is optional but costs nothing, so the style's attribution text keeps it.
  - **No address search** in M20. Places and memory coordinates are picked on the map (fixed centre pin, drag the map) or with "Use where I am now". A suggested place name can come from Android's `Geocoder` (`getFromLocation` on a background thread on API 26–32, the listener version on 33+; check `Geocoder.isPresent()`; it is free and keyless but may return nothing). Do **not** call the public OSM Nominatim API from the app: its usage policy allows at most 1 request per second for the whole app, forbids autocomplete and needs an identifying User-Agent and caching. If search is wanted later, it needs our own proxy with caching or a paid provider, and is a separate decision.
  - **No offline map downloads.** OpenFreeMap allows them only with a unique User-Agent and size limits; we don't need them. MapLibre's normal tile cache is enough.
  - The public OpenFreeMap server comes with no guarantee. If the style or tiles don't load, the map area shows a placeholder card ("Map unavailable right now") and the rest of the screen (pill, distance, last update, buttons) still works. If OpenFreeMap ever goes away, only the style's URLs change (self-hosted OpenFreeMap or another tile host); the code stays.
- Pins are the two avatars as `SymbolLayer` icons (drawn to a bitmap with the design system's colours, re-made only when the avatar or its label changes, D-274). My pin shows my live dot; the partner's shows "2 min ago".
- Places as dashed `sky` circles with a label (GeoJSON polygon of the radius in a `FillLayer` + dashed `LineLayer`).
- Always-visible pill: "Both sharing" (mint), "Deniz paused" (amber) or "Only you" (text3).
- Bottom panel: distance between us, last update, partner battery (if known), buttons **On my way**, **Nudge**, **Pause**.
- Map is subscribed to `live_locations` realtime **only while the map is on screen**.

## 7. Battery and old devices

- Fused Location Provider with `PRIORITY_BALANCED_POWER_ACCURACY` for live mode, `PRIORITY_HIGH_ACCURACY` only during On my way.
- No work at all when sharing is not active.
- On the S7 Edge, test that the foreground service notification shows and can stop the trip.
- Map on the S7: one `MapView` at a time, created only when the map screen opens and destroyed when it leaves; `MapLibre.getInstance` lazily on first map, not at app start. Limit zoom to 3–17 and skip 3D buildings and hillshade (none in the dark style). Keep the style's layers few; every extra label layer costs frames on the Mali GPU. Update pins by changing the GeoJSON source data, never by rebuilding the style. Check that pan and zoom stay smooth and that memory goes back down after leaving the map.
- MapLibre adds native libraries for four ABIs (about 18 MB in the AAR). Dev APKs grow accordingly; M23 release builds use an app bundle, so phones download only their ABI.

## 8. Google Play requirements (M23)

- Data safety form: precise location, shared with the partner, not sold, deletable. The map loads tiles from OpenFreeMap, which sees the phone's IP address and which map area is viewed (no account, no positions sent by Flove); mention it in the privacy policy as a map provider.
- Background location declaration with a short video, needed only because of places. If Play rejects it, Places can be turned off by a remote flag (`app_config` table) while live mode keeps working.

## 9. Tests

- pgTAP: partner row hidden unless both consented, not paused, not expired, premium; consent off deletes the row; max 5 places; `report_place_event` rejected without consent.
- Unit: mode state machine, On-my-way stop conditions, geofence registration diff.
- Screenshot: consent screen in each state (none, me only, partner only, both, paused), map panel without a real map (MapLibre needs OpenGL, which Robolectric doesn't have, so tests use the placeholder).
- Unit: the style JSON parses, contains the attribution and points only at `tiles.openfreemap.org`.
- Manual phone test script in `docs/plan/M20-location.md`.
