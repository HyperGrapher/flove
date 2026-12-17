# M07: Push notifications

**Goal:** the partner's actions reach the other phone as notifications in the receiver's language, with channels, deep links, per-type preferences, quiet hours, and a daily "new questions" push, all delivered reliably through an outbox.

**Depends on:** M06. **Branch:** `m07-push`.

**Read first:** `docs/design/09-notifications.md` (all), `02-backend.md` §4.4, §6, §7, `05-feed.md` §1 (push column), `11-ci-cd.md` §5.

## Scope

**In:** Firebase Messaging (no other Firebase SDK), google-services plugin applied only when `app/google-services.json` exists, `push_tokens`, `notification_prefs`, `notification_outbox`, outbox trigger, `send-push` Edge Function (FCM HTTP v1 with a service-account JWT), `push-retry` and `daily-sets-and-new-day-push` cron jobs, `cleanup` job, notification channels, `FloveMessagingService`, `SyncWorker`, deep links `flove://open/{type}/{id}`, POST_NOTIFICATIONS pre-prompt, a temporary notification settings screen (per-type switches, quiet hours, ritual reminder time placeholder; moved into Settings in M16), DevTools "Send me a test push", push for existing events (`paired`, `question_answered`, `questions_completed`, `thread_message`, `premium_changed`).

**Out:** Feed tab (M08), ritual reminder job (M09), widgets refresh (M17; leave a hook).

## Backend

1. Tables and RLS from §4.4 (`push_tokens` own rows only; prefs own row; outbox no client access).
2. `register_push_token(token, label)`, `unregister_push_token(token)`, `set_notification_prefs(...)`, `send_test_push()` (testers or self only, to own tokens).
3. Trigger `after insert on feed_events`: build outbox row for the partner (skip actor), `title_key`/`body_key`/`args` per type (keys must exist in the app's strings), dedupe key (e.g. `question_answered:{couple}:{day}` to cap one per day), `silent` when in quiet hours (computed in the recipient's `profiles.timezone`), `skipped` when the type is off. Then `net.http_post` to `<project_url>/functions/v1/send-push` with header `x-flove-hook: <push_hook_secret>` from Vault, body `{ "outbox_id": ... }`.
4. `send-push` (Deno/TypeScript): verify the header against env `PUSH_HOOK_SECRET`; claim the row (`update ... set status='sending' where id=$1 and status in ('pending','failed') returning *` using the service role); load the user's tokens; build the data message (`09-notifications.md` §2); get an OAuth token from the service account (env `FCM_SERVICE_ACCOUNT`, **base64-encoded JSON**, decode first; sign a JWT with RS256 via WebCrypto; cache the token until expiry); send per token; delete tokens FCM reports `UNREGISTERED`/`INVALID_ARGUMENT` for that token only; mark `sent`/`failed` with `attempts`, `next_attempt_at`. Unit tests with `deno test` and a mocked fetch.
5. Cron jobs: `push-retry` (every minute: re-post `pending` older than 30 s and `failed` due rows; reset stuck `sending` > 5 min), `daily-sets-and-new-day-push` (every 15 min: for couples whose day just started, create today's set and emit `new_day`, which pushes "New questions are here" unless the type is off), `cleanup` (daily).
6. pgTAP `040_push.test.sql`: outbox rules (actor excluded, prefs off → skipped, quiet hours → silent, dedupe), RLS on tokens and prefs, cron SQL functions callable and idempotent. (`pg_net` calls can be stubbed in tests by checking the queued `net.http_request_queue` row, or by wrapping the call in `private.post_push(id)` that tests replace.)

## Android

1. Gradle: add the google-services plugin to `app` conditionally: `if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")`; without it, `FirebaseApp` is not initialized and push code no-ops (guard with `FirebaseApp.getApps(context).isNotEmpty()`).
2. `core/notifications`: channels (§4), `NotificationBuilder` (keys → localized strings with args; fallback key), `FloveMessagingService`, `PushTokenRegistrar` (on token, on sign-in, on app start; delete on sign-out), `SyncWorker` (expedited; calls `SyncDispatcher`), `DeepLinkRouter` (`flove://open/{type}/{id}` → back stack).
3. Foreground suppression: don't show a notification for a subject whose screen is visible (a `VisibleSubject` holder updated by screens).
4. Notification permission pre-prompt card on Home after pairing (Android 13+ only); "Open settings" when denied.
5. Temporary `NotificationSettingsScreen` reached from the Home overflow menu.
6. DevTools: FCM token present yes/no, "Send me a test push".

## Strings

All `notif_*_title`/`notif_*_body` keys for current types, channel names and descriptions, pre-prompt texts: EN/DE.

## Tests

- Unit: notification key rendering with args (EN/DE), deep link parsing and back stack building, token registrar logic, foreground suppression.
- Deno tests for `send-push`.
- Screenshot: pre-prompt card, notification settings screen. Render a notification preview composable for 3 types (Robolectric can't render system notifications; test the builder's `NotificationCompat` fields instead).

## Acceptance criteria

- Partner answering a question → notification on my phone within seconds, in my language; tapping opens Reveal/Questions.
- Turning the type off stops it; quiet hours make it silent but Home still updates.
- New-day push arrives at the couple's day start.
- Without `google-services.json` the app builds and runs (no push).

## Phone test script

1. Both phones install the APK; Android 13+ phone shows the notification pre-prompt on Home → Allow. (S7 Edge has no prompt.)
2. Developer menu → "Send me a test push" → a Flove notification arrives.
3. Girlfriend answers a question with Burak's app closed → Burak gets "… answered a question" in his phone's language; tap → opens the questions.
4. Burak sets quiet hours covering now → girlfriend sends a thread message → no sound or banner, but the message is there when Burak opens the app.
5. Turn off "Answers" in notification settings → no notification for the next answer.
6. Wait for the day start (or set the day start a few minutes ahead in the SQL editor if needed) → "New questions are here".

## Setup by Burak

Section F of `docs/setup/before-you-start.md`: Firebase project, `GOOGLE_SERVICES_JSON`, `FCM_SERVICE_ACCOUNT_JSON`, `PUSH_HOOK_SECRET`, and the two Vault secrets.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): the push for the caller's device is sent by the real functions; add a bot action `new_day_ping` only if needed to trigger it. Add the `.b` app to Firebase for Flove B push (setup F). Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M07"), add a pgTAP case, and mention it in the PR.
