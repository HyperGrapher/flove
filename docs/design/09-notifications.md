# Notifications

Firebase Cloud Messaging is the only Firebase product used. Built in M07; every later milestone adds its types.

## 1. Pipeline

```
feature RPC ──► feed_events insert ──► trigger ──► notification_outbox row (per recipient)
                                                     │  pg_net http_post (immediately)
                                                     ▼
                                       Edge Function send-push ──► FCM HTTP v1 ──► partner's phone(s)
pg_cron push-retry (1 min) ─────────────────────────┘ (retries pending/failed with backoff)
```

Details of tables, vault secrets and retry in `02-backend.md` §4.4.

## 2. Message format

**Data-only messages** (no `notification` block), so the app always builds the notification itself in the user's language and can apply rules:

```json
{
  "message": {
    "token": "...",
    "android": { "priority": "HIGH", "ttl": "86400s", "collapse_key": "question_answered" },
    "data": {
      "v": "1",
      "event_id": "uuid",
      "type": "question_answered",
      "title_key": "notif_question_answered_title",
      "body_key": "notif_question_answered_body",
      "args": "{\"name\":\"Deniz\"}",
      "open": "flove://open/question/<id>",
      "silent": "false",
      "quiet": "false"
    }
  }
}
```

- `silent = "true"` during the recipient's quiet hours or for refresh-only events: no notification, but the app still syncs and refreshes widgets.
- `quiet = "true"` (event reminders in quiet hours, D-207): shown on the `reminders_quiet` channel without sound or banner. A reminder has no feed row, so a silent one would be lost. It is not silent and goes out with priority HIGH.
- Priority HIGH only for visible notifications (FCM may deprioritize apps that send HIGH without showing anything); silent messages use NORMAL.
- Unknown `title_key` (an older app version): show a generic "Deniz did something in Flove" from a fallback key.

Event reminders (M13): the title key says how far ahead (`notif_event_reminder_{now,10m,30m,1h,2h,today,tomorrow}_title`), a birthday or the anniversary carries `kind` (and `own`) so the app words it, and the link is `flove://open/event/<id>/<yyyy-mm-dd>`.

A new "Just me" event also pushes the partner, with `notif_event_added_title` ("Deniz added Dentist to the calendar"). Changes to it push nobody else, and it never reminds the partner (D-206).

## 3. On the phone

- `FloveMessagingService.onMessageReceived`: parse, enqueue an expedited `SyncWorker` with the event type (same `SyncDispatcher` as realtime), then show the notification unless silent or the app is in the foreground **on that subject's screen**.
- `onNewToken`: upsert into `push_tokens` (`register_push_token(token, device_label)`) when signed in; also on every sign-in and app start (cheap, idempotent).
- Sign-out deletes this device's token row and calls `FirebaseMessaging.deleteToken()`.
- Tap opens `MainActivity` with the `open` deep link (PendingIntent with a unique request code per event).
- Notification grouping: one group per type with a summary (Android 7+).
- Small icon: the white heart vector; accent colour: the type colour.

## 4. Channels (created at app start, names in both languages)

| Channel id | Name (EN) | Importance | Types |
|---|---|---|---|
| `partner` | From your partner | High | answers, feelings (and the question how you feel), ratings, appreciations, memories, letters, calendar events, games, check-ins, songs, guessing rounds and invitations to listen (M21A, M21D, M21E, M21G), thread messages, `trip_started`, `trip_near`, `trip_arrived` |
| `nudges` | Thinking of you | High, vibration pattern | `nudge_sent` |
| `reminders` | Reminders | Default | `new_day`, ritual reminder, `event_reminder` |
| `reminders_quiet` | Quiet reminders | Low, no sound or vibration | `event_reminder` in quiet hours |
| `places` | Places | Default | `place_arrive`, `place_leave` |
| `trip` | Sharing your location | Low (ongoing) | The sharing service: a trip or "always" (M20) |
| `system` | Account | Default | pairing, `unpaired`, premium, couple settings |

Users can mute channels in system settings; in-app per-type switches are separate (server-side, stop pushes at the source).

## 5. Permission (Android 13+)

Ask `POST_NOTIFICATIONS` after pairing on Home, with a short pre-prompt card ("Know when Deniz answers"), not on first launch. If denied, Settings → Notifications shows a banner with "Open settings". On Android 8–12 (the S7 Edge) no runtime permission is needed.

## 6. Preferences and quiet hours

- `notification_prefs.types`: per-type on/off (defaults all on). Turning a type off marks its outbox rows `skipped`.
- Quiet hours (`quiet_start`, `quiet_end` in minutes, in the user's profile timezone): pushes become silent data messages, no sound or banner. Nudges respect quiet hours too. Event reminders are the exception: they are shown quietly (D-207).
- Ritual reminder time (default 21:00, can be off): sent only if I have not rated today.
- Rate limits to stay kind: at most one `question_answered` push per recipient per couple day (later answers update silently), thread messages collapse by subject (`collapse_key`), nudges limited server-side (20 per day).

## 7. Widgets refresh

- Every push (silent or not) runs the `SyncWorker`: it waits for the session, fetches what changed and draws all placed widgets again (`WidgetUpdater`).
- What changes a widget but pushes nothing (an ended feeling, a later answer, a changed date, a type that is switched off) sends a silent message of kind `refresh` (D-308, trigger `private.enqueue_widget_refresh`).
- Only where a widget is placed (D-315): the app keeps a `widgetsPlaced` flag and sends it with its push token (`set_push_token_widgets`, column `push_tokens.widgets`); the trigger needs a token of the recipient with the flag, and a phone without a widget drops a `refresh` that reaches it anyway.
- While the app runs, every change in Room reaches the widgets.
- A one-time job draws them at the next moment something turns by itself: a new day, a feeling that ends.
- Every 6 hours a WorkManager job fetches (no `updatePeriodMillis`). Both jobs exist only while a widget is placed.

## 8. Testing without a second phone

- DevTools "Send me a test push" calls an RPC that writes a test outbox row to my own tokens.
- Edge Function unit tests mock FCM.
- pgTAP: outbox rows created per rules (prefs off → skipped, quiet hours → silent flag, actor never notified, dedupe).
- Manual: Burak and his girlfriend check each type in the milestone's phone test script.

## Memory side asked (review M11)

`memory_side_asked` is a switchable push type on the partner channel. It reaches the partner who has not written their side of a memory yet and opens that memory (`flove://open/memory/{id}`). Title args carry the memory title. The ask is limited to once per 12 hours per memory (`FLOVE:LIMIT_REACHED:ask_pace`); a partner whose side already exists gets `FLOVE:CONFLICT`.
