# Premium

One subscription covers both partners. The free tier stays generous. Premium is built and enforced from M06, but **Google Play Billing is the last milestone (M24)**. Until then, Burak and his girlfriend test premium with a tester switch.

## 1. What is free and what is premium

| Area | Free | Premium |
|---|---|---|
| Daily questions | 4 a day from the free catalog, full reveal and threads | Premium question packs mixed in, full question history and search |
| Tonight ritual, moods | Everything | Same |
| Appreciations | 5 per person per day | Unlimited |
| Memories | Unlimited memories, 10 photos each | 30 photos each |
| Letters | 3 letters your partner hasn't opened yet, text only | Unlimited, with a photo |
| Streak | Shared streak, 1 freeze per week | 2 freezes per week |
| Explore games (M14, M15) | Every game type with its free starter deck (fresh prompts each round until the deck is used up), full reveal, reactions, threads and results of every round; Grow Together check-up once per calendar month; the last 10 rounds in history; on What we've learned the love map, counts and the current experiment | Every deck (the premium decks and new ones), Grow Together any time, the full history and timeline, everything on What we've learned |
| Check-in, date ideas, What fills your cup, bucket list, repair guide (M16) | Yes (premium date ideas marked in content) | Same, plus premium date ideas |
| Calendar | Everything | Same |
| Location and places | No | Yes (both must consent) |
| Memories on the map (the "Places" view, choosing a spot) | Shown locked; spots from before are kept | Yes |
| Widgets | Love-gradient style | Glass and warm styles |
| Songs: sharing, Today's song, Song of the moment, Our songs, search, moments, playing, Guess the song, Spotify account, Listen together (M21A to M21C, M21E to M21G) | Everything | Same |
| Hum it (M21D) | 3 hums a week per person, guessing always | No weekly limit (proposal, D-S07) |

Changing this table is a product decision: record it in `docs/progress/decisions.md`.

## 2. Entitlement model (server is the source of truth)

- `couples.premium_source`: `none`, `test`, `play`. `couples.premium_until`: null for `test`, the expiry for `play`.
- `public.is_premium(couple uuid)`: `premium_source = 'test' or (premium_source = 'play' and premium_until > now())`.
- Every premium rule is checked **in Postgres** (functions raise `FLOVE:PREMIUM_REQUIRED`, RLS uses `is_premium` for location). The app only decides what to show.
- The app reads entitlement from the `couples` row (Room), refreshed on start and through the realtime `couples` UPDATE, and exposes `PremiumState(isPremium, source, until)` from `core/premium`.

## 3. Tester switch (M06)

- `profiles.is_tester` is set by Burak in the Supabase SQL editor for his and his girlfriend's accounts (exact SQL in `docs/setup/before-you-start.md`). No app code can set it.
- `set_test_premium(on bool)`: security definer; raises `FORBIDDEN` unless the caller `is_tester`; sets `premium_source` to `test` or `none` for the caller's couple (never overwrites `play`). Emits `premium_changed` so the partner's app updates.
- DevTools (testers only) shows a switch "Test premium for our couple". The Premium screen shows a small "Turn on test premium" link for testers.
- Test premium stays available in release builds for tester accounts only. It is harmless for others because the server checks `is_tester`.
- Before the public launch (M23), Burak decides whether to keep the tester flag; it stays useful for support.

## 4. Gating in the app

- `PremiumGate(feature) { ... }` composable: shows content when premium, otherwise a small locked teaser that opens the Premium screen with the feature highlighted.
- Premium items are **shown, not hidden** (crown badge on games, "Premium" pill on location), so people see what they would get.
- When the server returns `PremiumRequired`, show the same paywall entry (covers stale client state).
- Limit errors (`LIMIT_REACHED:appreciations`, `LIMIT_REACHED:sealed_letters`, `LIMIT_REACHED:photos`) show a friendly sheet: what the limit is, "Premium removes it", and "Not now".

## 5. Losing premium

- Content created while premium stays readable (extra photos, letters with photos, premium game results: rounds finished while premium stay readable in history forever, `game_rounds.premium_at_finish`).
- New premium actions are blocked; location stops (server deletes live rows; places stop reporting); widget falls back to the free style.

## 6. Play Billing (M24, last)

- Products: one subscription `flove_premium` with base plans `monthly` and `yearly`, offer `trial7` (7-day free trial). Prices set in Play Console (old plan: $5.99/month, $39.99/year).
- Flow: Premium screen loads `ProductDetails` → `launchBillingFlow` with `obfuscatedAccountId = sha256(couple_id)` → on purchase, the app sends the purchase token to the `play-billing` Edge Function → the function verifies with the Google Play Developer API (`purchases.subscriptionsv2.get`) using a service account, acknowledges, and sets `premium_source = 'play'`, `premium_until`.
- Real-time developer notifications (Pub/Sub push to the same function) handle renewals, cancellations, grace period, account hold, refunds.
- One purchase covers the couple. If both partners try to buy, the second sees "Premium is already on for both of you". If the buyer unpairs, premium stays with the buyer's next couple (`premium_source` moves with a `purchases` table keyed by purchase token and user).
- "Restore purchases" button calls `queryPurchasesAsync` and re-verifies.
- License testers in Play Console get test cards; internal testing track required.

## 7. Tests

- pgTAP: `is_premium` cases, `set_test_premium` refused for non-testers, never overwrites `play`, every premium-gated function raises `PREMIUM_REQUIRED` for free couples.
- Unit: `PremiumGate`, limit error mapping.
- Screenshot: Premium screen free (before M24: "Coming soon"), premium active (test), limit sheet.
