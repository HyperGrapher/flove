# M17: Home-screen widgets

**Goal:** four Glance widgets that stay fresh through pushes: Days together, Next together countdown, Partner feeling (shows the active feeling, or nothing once it expired) with a tap-to-nudge heart, and Today's questions.

**Depends on:** M16. **Branch:** `m17-widgets`.

**Read first:** mockup `20-widgets.html`; `04-screens.md` §6; `09-notifications.md` §7; Glance docs (AppWidget, `actionRunCallback`, testing).

## Scope

**In:** `widget` module with 4 `GlanceAppWidget`s and receivers, widget previews (`previewLayout`, and generated previews on Android 15+ where supported), data from Room through a small `WidgetDataRepository`, refresh from `SyncWorker` on relevant events (mood, nudge, answers, day change, events), periodic refresh every 6 h with WorkManager, tap actions (open screen via deep link; heart → `send_nudge` through an `ActionCallback` with a short-lived "sent" state), styles: free love-gradient, premium glass and warm (per-widget configuration activity to pick the style; premium styles locked for free couples), signed-out and not-paired states.

**Out:** lock-screen widgets, Wear OS.

## Android

1. Glance layouts sized per mockup: 2×2 Days together, 2×2 Countdown (with card art), 4×1 Partner mood + heart, 4×1 Today's questions ("Deniz is waiting for you" when partner answered and I haven't).
2. Glance cannot use Compose `Brush` directly on all versions: draw gradients as bitmap/vector drawable backgrounds; on API 31+ use rounded corners from the system, on 26–30 provide rounded drawables.
3. "Glass" style: translucent `surface` 60% with border; true blur is not available in widgets on any version.
4. Text sizes follow widget size (`SizeMode.Responsive` with 2–3 sizes).
5. Configuration activity: style picker with live preview; premium gating.
6. Respect quiet hours: refresh silently, no visible change beyond content.

## Tests

- Glance unit tests (`runGlanceAppWidgetUnitTest`) for each widget's content in each state.
- Screenshot: Compose previews mirroring each widget layout (free, glass, warm) in modern-en and small-de (approximation; real rendering checked on phones).

## Acceptance criteria

- Adding each widget works on Android 8 (S7 Edge launcher) and a current launcher; content updates within seconds of the partner's mood change or nudge while the app is closed.

## Phone test script

1. Long-press the home screen → Widgets → Flove → add all four.
2. Partner changes mood → the mood widget updates within a few seconds (app closed).
3. Tap the heart on the mood widget → partner's phone vibrates.
4. Partner answers a question → the questions widget says they are waiting for you.
5. With test premium, reconfigure a widget to the warm style; without it, premium styles show a lock.
