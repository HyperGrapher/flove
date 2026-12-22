# M06: Question bank and premium foundation

**Goal:** a year of questions in English and German through a content pipeline, plus the premium system end to end without payments: entitlements on the server, gating in the app, a tester switch, DevTools, and the paywall screen.

**Depends on:** M05. **Branch:** `m06-content-premium`.

**Read first:** `docs/design/12-content.md`, `07-premium.md`, `08-i18n.md` §2 and §4, mockup `18-premium.html`, `04-screens.md` (Premium, DevTools).

## Scope

**In:** `content/` question packs (400+ free in 8 categories, 200+ premium in 4), `tools/content/build_content.py` + tests, generated content migrations, the starter questions from M05 moved into `content/` (same keys), `set_test_premium`, `premium_changed` event, `PremiumState`, `PremiumGate`, limit-error sheet, Premium screen (no purchase), DevTools (premium switch, gallery, app info, logs, show onboarding), Settings entry point stub for DevTools (a temporary overflow menu item on Home until M17, testers only), question history screen (premium).

**Out:** Play Billing (M24), widget styles (M18), other premium features (their milestones apply `PremiumGate`).

## Content

1. Categories (example, final names in content): Everyday, Firsts, Dreams, Favourites, Family and friends, Little habits, Us, Gratitude (free); Deep talks, Intimacy of mind (non-sexual closeness), Big plans, Spicy-but-kind debates (premium).
2. Mix across kinds and depth so `get_today_set` can always pick one of each kind and the depth mix.
3. German written natively in du-form (`08-i18n.md` §2). Tone rules in `12-content.md` §5.
4. `build_content.py`: validate (rules in `12-content.md` §2), compile changed items to `supabase/migrations/<ts>_content_vN.sql`, maintain `content/.manifest.json`, `--check` mode for CI. Unit tests for validation errors and idempotent output.
5. The PR description lists 20 random questions in EN and DE for Burak and his girlfriend to review.

## Backend

- `set_test_premium(on)` (testers only), `premium_changed` event, pgTAP for `is_premium`, `set_test_premium` refusal for non-testers, no overwrite of `play`, `get_today_set` excludes premium questions for free couples and includes them for premium.
- `question_history(before date, limit int)`: premium only (`PREMIUM_REQUIRED` otherwise); returns past sets with both answers where both answered.

## Android

1. `core/premium`: `PremiumRepository` (from the `couples` row; realtime `couples` UPDATE refresh), `PremiumState`, `PremiumGate` composable, `LimitReachedSheet`.
2. `feature/premium`: Premium screen per mockup with crown placeholder, free-forever box, premium list, plan cards showing "Coming soon" (prices not shown before M24), tester link "Turn on test premium", active state with source.
3. `feature/devtools`: entry only when `profiles.is_tester`; screens from `04-screens.md`. Log ring buffer in `core/common` (`Log` wrapper writes last 500 lines, no message bodies or answers).
4. Question history screen behind `PremiumGate`, reached from Questions' top bar.
5. Hook `SyncDispatcher` for `premium_changed`.

## Tests

- Python unit tests for the content script (run in `ciCheck` via a Gradle `Exec` task or in `supabase.yml`; pick one and document it).
- Unit: `PremiumGate` states, limit error mapping, DevTools visibility.
- Screenshot: Premium (free, test premium active), LimitReachedSheet, DevTools, Question history (premium and gated). modern-en + small-de.

## Acceptance criteria

- `build_content.py --check` passes; content migration applies; question counts as targeted; every item has DE.
- Tester accounts can switch premium on and off; the partner's app reflects it within seconds; non-testers never see DevTools.
- Premium questions only appear for premium couples (verified by pgTAP).

## Phone test script

1. Burak (after the SQL in setup section E): Home overflow menu → Developer → "Test premium for our couple" on.
2. Girlfriend's phone: open Premium (Home menu): "Premium is on for both of you · Test".
3. Questions → history icon → past days with both answers.
4. Turn test premium off → history shows the premium teaser.
5. Read the 20 sample questions in the PR in both languages and comment on any that feel wrong.

## Setup by Burak

Section E of `docs/setup/before-you-start.md` (needed since M04A; if not yet done, do it now): mark both accounts as testers in the SQL editor.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): nothing to act (premium follows the couple); the Test partner screen moves into DevTools here, and setup section E is no longer first needed here (it is needed from M04A). Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M06"), add a pgTAP case, and mention it in the PR.
