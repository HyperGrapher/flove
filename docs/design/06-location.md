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
- Turning consent off or losing premium: the server deletes my `live_locations` row (trigger) and the app stops all location work.
- Consent status is visible to both on the Location screen, the Us tile, and the map pill.

## 3. Modes (simplified)

1. **While we're both sharing** (`live`): the app reports my position **only while the app is in the foreground** (map or app open), every 60 s or 100 m. No background tracking. This avoids `ACCESS_BACKGROUND_LOCATION` for live sharing.
2. **On my way** (`on_my_way`): a one-trip mode started from the map ("On my way to Deniz, for up to 2 hours"). Runs a **foreground service** (`foregroundServiceType="location"`, persistent notification "Sharing your trip with Deniz · Stop") reporting every 60 s / 150 m, stopping when I arrive within 150 m of the partner, after 2 h, or when I tap Stop. `expires_at` is set so the server hides the row afterwards even if the phone dies.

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

- Google Maps Compose with a dark map style JSON matching the tokens (`bg` land, `card2` roads, muted labels). Requires `MAPS_API_KEY` (a Google Cloud key restricted to the Android app's package and SHA-1, provided as a secret; see setup). If the key is missing, the map area shows a placeholder card and the rest of the screen still works.
- Pins are the two avatars (custom markers drawn from a Compose bitmap). My pin shows my live dot; the partner's shows "2 min ago".
- Places as dashed `sky` circles with a label.
- Always-visible pill: "Both sharing" (mint), "Deniz paused" (amber) or "Only you" (text3).
- Bottom panel: distance between us, last update, partner battery (if shared), buttons **On my way**, **Nudge**, **Pause**.
- Map is subscribed to `live_locations` realtime **only while the map is on screen**.

## 7. Battery and old devices

- Fused Location Provider with `PRIORITY_BALANCED_POWER_ACCURACY` for live mode, `PRIORITY_HIGH_ACCURACY` only during On my way.
- No work at all when sharing is not active.
- On the S7 Edge, test that the foreground service notification shows and can stop the trip.

## 8. Google Play requirements (M23)

- Data safety form: precise location, shared with the partner, not sold, deletable.
- Background location declaration with a short video, needed only because of places. If Play rejects it, Places can be turned off by a remote flag (`app_config` table) while live mode keeps working.

## 9. Tests

- pgTAP: partner row hidden unless both consented, not paused, not expired, premium; consent off deletes the row; max 5 places; `report_place_event` rejected without consent.
- Unit: mode state machine, On-my-way stop conditions, geofence registration diff.
- Screenshot: consent screen in each state (none, me only, partner only, both, paused), map panel without a real map (map replaced by a placeholder in tests).
- Manual phone test script in `docs/plan/M20-location.md`.
