# Location sharing and places

Mockups: `16-location.html` (consent) and `17-map.html` (map and places). Built in **M20**, premium only. Burak asked to keep live location and geofences, but only when **both** partners switch it on, and simplified where needed. This is that simplified version.

## 1. Promise (shown on the Location screen, in plain words)

- Nothing is shared until both of you say yes.
- You both always see whether sharing is on.
- Pause any time, no reason asked. Deniz sees "Paused", never why.
- Flove keeps only your latest position, no history. Places only record arrivals and departures.
- You can each choose places and hear when the other arrives or leaves. Neither of you sees which places the other chose.
- Stop sharing and your position is deleted at once. Without a connection your phone goes quiet at once, and the server hears of it as soon as you are online.

## 2. Consent model

- `location_consent` row per user per couple: `consented`, `mode`, `paused`.
- Sharing is **active** only when: both `consented`, neither `paused`, and `is_premium(couple)`. RLS on `live_locations` enforces this, so a partner's position is unreadable otherwise even if the app is wrong.
- Turning consent on while the partner has not: shows "Waiting for Deniz" and emits `location_consent_changed` (a "Needs you" item for the partner: "Deniz would like to share locations").
- Turning consent off, pausing or losing premium: the server deletes my `live_locations` row (trigger) and the app stops all location work. The yes itself stays when premium ends, so sharing goes on when it is back (D-270).
- **A pause, "Stop trip" and "Stop sharing" count at once, also offline** (D-331). The phone keeps the wish (`location-wish` next to the `location` document), lays it over what the server said last, sends no position and no place event while it waits, and a WorkManager job tells the server once online. No older answer takes it back. "Go on" removes an unsent pause; a new yes or trip is sent after the wish. The Location screen and the map say "Paused on this phone. Deniz hears about it when you're online."
- When the couple is over, whoever ended it, the phone deletes both documents, the circles, the job and the service at once.
- Consent status is visible to both on the Location screen, the Us tile, and the map pill.

## 3. Modes

Each of us chooses "How you share" for themself; nothing I do changes my partner's mode, and the Location screen names what they chose. (Extended after Burak's phone test, D-320 to D-323.)

| Mode | When my position is told | What stays afterwards |
|---|---|---|
| **Always share location** (`always`) | Every minute, also while Flove is closed | The last position, for a week |
| **While Flove is open** (`live`) | Every 60 s or 100 m while my app is open | The last position, for a week |
| **"On my way" only** (`on_my_way`) | Only during a trip; places go on (D-333) | Nothing |

- **Last seen:** while a partner's app is closed, the map keeps their pin at the last position with its time ("Last seen 3 h ago. Updates when Deniz opens Flove."). Only the latest position exists, never a history.
- **On my way** starts from the map's button with a sheet that says until when, what the partner hears and what comes after. It switches **my** mode to `on_my_way` and remembers the one before (`mode_after`); when the trip ends, for whatever reason, that mode is back. Choosing another mode on the Location screen ends the trip.
  - It ends when we are **together**, when I tap Stop (map or notification), pause, or after 8 hours. The server decides "together" after each report, from the last known position of the partner, so it works while their app is closed.
  - **Together** is within 50 m, or as far as the two phones may be wrong (the sum of their accuracies), up to 150 m: indoors a phone is often unsure by 40 m or more. An old position does not count (D-332): older than 10 minutes, it neither says "Together" at the start nor ends a trip that has not been apart yet; older than 24 hours, it never ends one. Arriving at a partner whose Flove is closed still ends the trip. While a trip runs the button is always "Stop trip". The same rule disables the button on the map ("Together"). The map uses this phone's own reading for that, which is not sent, so the button wakes up by itself when we part.
  - **Pushes:** `trip_started` when it begins (not when we are already together, nor twice for one trip), `trip_near` once within 1 km (not if the trip started closer), `trip_arrived` when together (each replaces the one before). Both are high priority, so they arrive with the app closed; in quiet hours they come without a sound.
  - The state is on the server (`trip_until`), so "Stop trip" is there again after closing and opening the app.
- **One foreground service** (`SharingService`, `foregroundServiceType="location"`) does both trips and `always`, because Android 12+ does not let an app start a second one from the background when a trip ends. Its notification says which one runs and has "Stop trip" or "Pause". While the partner is paused it reads nothing, and the 15-minute job asks the server whether they went on.
- **Keeping it alive:** the service is sticky; opening the app starts a missing one; a restart of the phone and an app update start it from their broadcasts; and a WorkManager job (`SharingWatch`) looks every 15 minutes. Where Android refuses to start a service, that job reports the position itself, so the worst case is a position about 15 minutes old.
- In Android's deep sleep (phone lying still, screen off for long) reports can pause; the phone has not moved then, but "Updated" gets older.

## 4. Places (the old geofences)

- Each of us has up to 5 places (home, work, gym...), each with a name, centre and radius 100–1000 m (default 200). **A place is always about the partner and private to its maker** (D-327): only the maker sees it (list, map, editor, export), only the maker is told, and the feed row is for them alone (`feed_events.only_for`).
- The partner's phone has to notice the arrival, so it gets the bare circle (`watch`: id, position, radius), without name or picture, and the app shows nothing of it. What the partner does see is that places exist at all: the promise on the Location screen says so, and a card asks for the permission when it is missing.
- Uses the Play services **Geofencing API** registered on each phone for the circles about that user. Transitions (enter/exit, `loiteringDelay` 2 min to avoid flapping) trigger a `BroadcastReceiver` that enqueues a WorkManager job calling `report_place_event`.
- Geofencing needs `ACCESS_BACKGROUND_LOCATION` on Android 10+. It is needed on the phone the place is about, not on the maker's. That phone's Location screen shows a card ("Deniz would like to know when you arrive") that leads to an explanation and then to Android's question. Without it nothing is reported. Android 8 and 9 (the S7 Edge) do not have a separate background permission; fine location covers it.
- A pause, a no and the end of premium close an open arrival (`places_closed_at`, D-334): afterwards "at Home" is gone and the next arrival is told again.
- The phone remembers in which circles it is. When they are set up again (restart, update, location was off) and it is clearly outside one it was in, it tells the departure nobody noticed.
- When location is switched off, Android drops all circles (`GEOFENCE_NOT_AVAILABLE`); a job registers them again, later and later, until it works.
- The editor keeps the exact point; only a finger on the map or "Where I am now" changes it. The server treats less than 5 m as the same spot and keeps the stored one.
- Re-register geofences after reboot (`BOOT_COMPLETED` receiver), app update, and when places change (realtime/FCM signal).
- Events only, no positions: "Deniz arrived at Home", "Deniz left Work". Place events respect quiet hours like any push.

## 5. Permissions flow

1. Location screen explains, then asks `ACCESS_FINE_LOCATION` (+ coarse) only when the user taps "Share my location".
2. "Approximate only" chosen: still works for live mode with a note that the pin is rough; places need precise location.
3. Background location only for places (§4) and for `always` (§3), each with its own explanation first, through the system settings page on Android 11+. Without it `always` can't be chosen; when it is taken away later, a card says that sharing works only while Flove is open. Trips don't need it: they start from the open app.
4. Notification permission (Android 13+) is asked earlier in M07; the On-my-way foreground service needs it to show its notification.
5. Denied twice: show a card with "Open settings", for "Allow all the time" too.
6. Before the first "always" and the first trip, Android 13+ asks for notifications. "Always" with notifications off shows a card with "Turn on".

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
- Bottom panel: distance between us, last update, partner battery (if known), buttons **On my way** (or **Stop trip**, or a resting **Together**), **Nudge**, **Pause**.
- Map is subscribed to `live_locations` realtime **only while the map is on screen**.

## 7. Battery and old devices

- Fused Location Provider with `PRIORITY_BALANCED_POWER_ACCURACY` for live mode and `always`, `PRIORITY_HIGH_ACCURACY` only during On my way and, for the distance, while the map is on screen.
- No work at all when sharing is not active.
- On the S7 Edge, test that the foreground service notification shows and can stop the trip.
- Map on the S7: one `MapView` at a time, created only when the map screen opens and destroyed when it leaves; `MapLibre.getInstance` lazily on first map, not at app start. Limit zoom to 3–17 and skip 3D buildings and hillshade (none in the dark style). Keep the style's layers few; every extra label layer costs frames on the Mali GPU. Update pins by changing the GeoJSON source data, never by rebuilding the style. Check that pan and zoom stay smooth and that memory goes back down after leaving the map.
- MapLibre adds native libraries for four ABIs (about 18 MB in the AAR). Dev APKs grow accordingly; M23 release builds use an app bundle, so phones download only their ABI.

## 8. Google Play requirements (M23)

- Data safety form: precise location, shared with the partner, not sold, deletable. The map loads tiles from OpenFreeMap, which sees the phone's IP address and which map area is viewed (no account, no positions sent by Flove); mention it in the privacy policy as a map provider.
- Background location declaration with a short video, needed because of places and `always`. If Play rejects it, Places can be turned off by a remote flag (`app_config` table); `always` would have to go in an update (nobody can choose it without the permission), while live mode and trips keep working.

## 9. Tests

- pgTAP: partner row hidden unless both consented, not paused, not expired, premium; consent off deletes the row; max 5 places each; the partner can't read, change or hear about my places; `report_place_event` rejected without consent.
- pgTAP (`144`): `always`, the switch to a trip and back for every way it ends, near and arrived pushes, "together" with unsure phones, quiet hours.
- pgTAP (`145`): old positions and trips, closed arrivals, exact places, no `anon` rights, one `trip_started` per 10 minutes.
- Unit: the wish that waits, an unpair, a missed departure, lost circles, the wake lock.
- Unit: what the background does per state (`BackgroundRules`), the service's run from trip to always, the 15-minute watch, geofence registration diff.
- Screenshot: consent screen in each state (none, me only, partner only, both, paused), map panel without a real map (MapLibre needs OpenGL, which Robolectric doesn't have, so tests use the placeholder).
- Unit: the style JSON parses, contains the attribution and points only at `tiles.openfreemap.org`.
- Manual phone test script in `docs/plan/M20-location.md`.
