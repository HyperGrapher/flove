# M16: Settings and account

**Goal:** a complete Settings screen: profile, couple settings (start date, day start), notifications, language, sign-out, unpair, delete account, data export, about and licences. Replaces all temporary menus.

**Depends on:** M15. **Branch:** `m16-settings`.

**Read first:** mockup `19-settings.html`; `04-screens.md` (Settings); `02-backend.md` §4.1 (unpair), §4.12 (account); `08-i18n.md` §1 (per-app language); `09-notifications.md` §6.

## Scope

**In:** `feature/settings` with all groups, profile editing (photo, name, birthday), couple settings with `couple_settings_changed` event, notifications (move the temporary screen here), language (System default / English / Deutsch via `AppCompatDelegate.setApplicationLocales`, also saved to `profiles.locale`), unpair flow (export offer, confirmation by typing the partner's name, push to partner), `delete-account` and `export-data` Edge Functions, account deletion flow (re-authentication by password or Google, final confirmation), OSS licences screen (AboutLibraries or `oss-licenses` equivalent that does not need Play services), remove the temporary Home overflow menu; "Hidden calendar events" to bring back hidden birthdays and the anniversary (`set_event_hidden`, M13 review L11); DevTools entry under Settings for testers.

**Out:** privacy policy hosting (M22 adds the real URL; show placeholders now), email change (keep simple: show email, no change), Play subscription management (M23).

## Backend

1. `update_profile(display_name, birthday, avatar_path)` (or RLS-protected update), `update_couple_settings(day_start, together_since, timezone)` (either partner; emits `couple_settings_changed`; changing day start takes effect from the next day to avoid double sets).
2. `delete-account` function per §4.12; `export-data` function; both with Deno tests (mocked admin client) and an integration test against local Supabase if practical.
3. pgTAP: `update_couple_settings` permission and event; `unpair` behaviour; data of an ended couple not readable.

## Android

1. Settings screen grouped per mockup (type colours on notification rows), each row navigates or toggles.
2. Profile editor; couple settings editors (start date picker, day start time picker with explanation "Both of you get new questions at this time").
3. Language picker: applies immediately (activity recreates), stored on the server.
4. Unpair: explain consequences, offer export, type partner's name to confirm, call `unpair`, go to Pairing.
5. Delete account: explain, offer export, re-authenticate, confirm, call function, sign out locally, show a goodbye screen.
6. Export: call function, show progress, then share sheet / save via `ACTION_CREATE_DOCUMENT`.
7. About: version name and code, links (placeholders until M22), licences.

## Strings

All settings texts, confirmations and warnings: EN/DE.

## Tests

- Unit: settings ViewModels, unpair confirmation logic, language switching state.
- Screenshot: Settings (tester and non-tester), each sub-screen, unpair and delete confirmations. modern-en + small-de.

## Acceptance criteria

- All settings persist and sync to the partner where shared.
- Delete account removes the user from Supabase Auth and their files; the partner's app handles the ended couple gracefully.
- Export produces a readable JSON with photo links.

## Phone test script

1. Settings → Language → Deutsch: the app switches at once; the partner's notifications to you arrive in German.
2. Change day start to 06:00 → the partner's Settings and the Questions header show it from tomorrow.
3. Export my data → save the file → open it in a file viewer.
4. With a **test account pair** (not your real accounts): Unpair → both go back to Pairing. Then delete one test account → sign-in with it fails; the other test account sees the pairing screen.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): the bot's side of unpair; account deletion of the bot is already in `dev_remove_partner`. Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M16"), add a pgTAP case, and mention it in the PR.
