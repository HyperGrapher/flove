# M24: Google Play Billing (last)

**Goal:** real subscriptions through Google Play, verified on the server, shared by the couple, with restore and renewal handling. The tester switch keeps working for testers.

**Depends on:** M23 (app on the internal track). **Branch:** `m24-billing`.

**Read first:** `docs/design/07-premium.md` §6; Google Play Billing Library docs (current major version); Play Developer API `purchases.subscriptionsv2`; Real-time developer notifications.

## Scope

**In:** Play Billing Library (newest stable), `BillingRepository` (connect, query `ProductDetails`, launch flow, observe purchases, acknowledge via server), Premium screen with real offers (monthly, yearly, 7-day trial; prices from Play), `purchases` table (purchase_token pk, user_id, couple_id, product_id, base_plan, state, expires_at, acknowledged, raw jsonb), `play-billing` Edge Function (verify token, acknowledge, update `couples.premium_source = 'play'` and `premium_until`), RTDN Pub/Sub push endpoint in the same function (authenticated by a shared token in the push URL or OIDC audience check), restore purchases, manage subscription link (`https://play.google.com/store/account/subscriptions?sku=...&package=...`), unpair/delete account rules for active subscriptions (premium follows the buyer), grace period and account hold states in the UI.

**Out:** one-time purchases, promo codes UI (Play handles redemption).

## Backend

- Migration for `purchases`, RLS (own rows read only), `is_premium` unchanged in shape (reads couples), triggers keep `couples.premium_until` in sync with the newest valid purchase of any current member.
- `play-billing` function with Deno tests using recorded API fixtures; secret `PLAY_SERVICE_ACCOUNT` (base64 JSON) added to `supabase.yml`'s secret step and the prod workflow.
- pgTAP for purchase → premium mapping, expiry, refund (state revoked), unpair moves premium with the buyer.

## Android

- Premium screen: offers with prices and trial text from `ProductDetails`, buy buttons (`Premium` variant), legal text (auto-renew, cancel in Play), restore, manage; "Premium is already on for both of you" when active; tester link stays for testers.
- After purchase: show "Activating…" until the server confirms (realtime `couples` update), with a timeout and retry.

## Tests

- Unit: billing state machine with a fake `BillingClient` wrapper; screenshot of the Premium screen with offers (fake product details), active, grace period.

## Phone test script (Play internal testing build, license testers)

1. Premium → yearly with trial → Play test card → "Activating…" → premium on for both phones.
2. In Play Store → Subscriptions → cancel → the app shows premium until the end date.
3. Uninstall/reinstall → Restore purchases → premium still on.
4. Test premium switch (Developer) still works for tester accounts.

## Setup by Burak

Section K: subscription product and base plans in Play Console, license testers, Pub/Sub topic for RTDN, service account with Play Console access, secrets.
