# Decisions

Every choice that isn't obvious from the design docs, and every deviation from them, gets a row here with the reason. Newest at the bottom. Claude Code adds rows in its milestone PRs (`D-NN`, next free number); Burak can add or overrule any row.

Format:

```
### D-NN: Short title (MNN, YYYY-MM-DD)
Decision: what we do.
Why: the reason, in a sentence or two.
Instead of: what the docs said or what else was considered.
```

## Planning decisions (2026-12-16, agreed with Burak)

### D-01: Native Android rebuild, fresh start
Decision: Kotlin + Jetpack Compose, Android only. No code or data is migrated from the old React Native/Expo/Convex app (`flove-convex-app`); it is only a reference for ideas and content.
Why: Expo builds took 30+ minutes and Convex has no Kotlin client; a native app is faster to build in CI and runs better on old phones.

### D-02: Supabase backend, Firebase only for push
Decision: Supabase (auth, Postgres with RLS, realtime, storage, Edge Functions, pg_cron) and Firebase Cloud Messaging for push only.
Why: one backend with SQL, row-level security and a Kotlin client; FCM is the only reliable push on Android.

### D-03: Sign-in with email codes and Google
Decision: email + password verified with a 6-digit code, and Google via Credential Manager. No magic links, no other providers.
Why: codes work without deep-link setup; Google is what both testers use.

### D-04: App id and signing
Decision: `com.hypergrapher.flove`; release keystore in GitHub secrets like phone-webcam; every PR publishes a signed dev APK as a GitHub pre-release.

### D-05: Billing is the last milestone
Decision: Google Play Billing is M23, after release preparation. Until then, tester accounts (`profiles.is_tester`, set by Burak in SQL) switch premium on for their couple to test everything.
Why: Burak and his girlfriend test the full app, premium included, long before Play is involved.

### D-06: Languages English and German
Decision: English and German from M00 (German in du-form). Turkish later; adding a language is one `values-xx/strings.xml`, content files and the locale list (see `docs/design/08-i18n.md`).

### D-07: Dark theme only
Decision: one dark theme, lively and playful but not childish, tokens from the mockups (`docs/mockups/assets/css/flove.css`).

### D-08: Live location and places stay, simplified
Decision: premium, opt-in by both partners, can be paused or stopped any time; geofences limited to a few saved places (see `docs/design/06-location.md`).

### D-09: Activity tab becomes the partner Feed
Decision: chronological feed of everything the partner did, filters (Needs you, Unread, by type), floating date pill while scrolling (see `docs/design/05-feed.md`).

### D-10: Minimum Android 8.0
Decision: minSdk 26 so Burak's Galaxy S7 Edge works; design for modern phones (≈411 × 891 dp) and adapt to 360 × 640 dp.
