# Flove: product overview

Flove is a private app for two people in a relationship. It gives a couple a calm, two-minute daily ritual (questions hidden until both answer, an evening check-in, moods and small appreciations) and a shared space for memories, letters, plans and games.

This repository is a **fresh rebuild** of the old Expo / React Native / Convex app (`HyperGrapher/flove-convex-app`) as a **native Android app in Kotlin and Jetpack Compose**, backed by **Supabase**. The old app is a reference for product rules and content only. No code is copied from it, and no users or data are migrated.

## Who it is for

- Couples who want a light daily habit, not a therapy programme.
- Long-distance couples (letters, countdowns, time zones, location when both agree).
- For now: the owner and his girlfriend, testing every build on their phones. Later: Google Play.

## Product principles

1. **One small ritual a day.** Home shows today's stack (questions, tonight's ritual, how the partner feels). Everything else is one tap away.
2. **Fair and private.** Partner content stays hidden until both have shared (questions, ratings, game answers). Sealed letters stay sealed on the server. Location only works when both say yes.
3. **Together, not against each other.** One shared couple streak with a weekly freeze. No "who is ahead" scores.
4. **Lively, not childish.** Dark only, rose and violet, warm white text, pill buttons, a few hand-made 3D illustrations. Small celebrations, no confetti storms.
5. **Generous free tier.** Daily questions, tonight's ritual, moods, memories and the streak stay free forever. Premium adds packs, history, more game decks, letter photos, location and widget styles. One subscription covers both partners.
6. **Works on old phones.** Minimum Android 8.0 (API 26). The owner's Galaxy S7 Edge must run every build. Designs target modern phones and adapt down to 360 × 640 dp.

## Scope decisions (accepted from the Dec 15 review, with the owner's changes)

### Keep
- Daily questions hidden until both answer, with a discussion thread per question.
- Tonight's ritual: rate the day + one line, revealed when both rate (no mood: see Share your feeling).
- Share your feeling, any time of day: one of 12 moods, shown to the partner on Home for 12 hours or until the couple day ends.
- Appreciations and the appreciation jar.
- Memories with both partners' sides and "On this day".
- Open When letters.
- Shared calendar with automatic birthdays and anniversaries.
- Explore games: seven game types with replayable decks of fresh prompts (decks grow every week), team results with no winner (`13-explore-games.md`).
- **Live location sharing and places (geofences).** Premium, and only active when **both partners switch it on**. Simplified (see `06-location.md`).

### Change
- Question bank: from 40 questions to **at least 365**, tagged by category and depth, in English and German.
- One **shared couple streak** with a weekly freeze; no weekly competition.
- "Today" is computed **on the server** from the couple's time zone and day start time.
- Onboarding: **4 steps** (name, photo, start date, pair). Other questions are asked later, inside the feature that uses them. No paywall during setup.
- Home: one "Today" stack instead of seven cards.
- Letters: the server keeps a sealed letter's text hidden until delivery; both get a push when it arrives.
- Calendar: real pickers, working reminders and repeats, a "next time together" countdown.
- Notifications: every type actually sent, per-type settings, quiet hours.
- **Activity tab becomes the partner Feed**: a chronological timeline of what the partner did, with filters (Needs you, Unread, Include mine, by type, by time) and a floating date while scrolling. See `05-feed.md`.

### Remove
- The old Explore engine and legacy quiz screens.
- The 15-second presence heartbeat ("active 5 min ago" comes from the last write).
- Dev resets reachable from the app, tester bypasses, test pages, all iOS and web code.

### Add
- Home-screen widgets (Glance): days together, countdown, partner mood with "thinking of you", today's questions.
- "Thinking of you" one-tap nudge.
- Unpair, account deletion and data export.
- Password reset and email verification.
- Date ideas with matches, bucket list, What fills your cup (replaces a love languages quiz), weekly check-in, a calm "we had a fight" repair guide (non-AI).
- English and German from day one; Turkish later (see `08-i18n.md`).

### Later (not in this plan)
- AI helper for check-ins (opt-in for both), diary, wishlist, challenges, cycle/sleep/stress wellness features.

## Platform decisions

| Topic | Decision |
|---|---|
| Platform | Android only. No iOS, no web, no Kotlin Multiplatform. |
| Language / UI | Kotlin, Jetpack Compose, Material 3 with Flove's own dark theme. |
| Min / target SDK | minSdk 26 (Android 8.0), target the latest stable SDK. |
| Backend | Supabase: Auth, Postgres with row-level security, Realtime, Storage, Edge Functions, pg_cron. |
| Push | Firebase Cloud Messaging only (no other Firebase product). |
| Sign-in | Email + password (with 6-digit email codes for verification and reset) and Google (Credential Manager). |
| Languages | English and German now, Turkish later. All strings in resources. |
| App id | `com.hypergrapher.flove` |
| Signing | Release keystore stored in GitHub secrets, same as the phone-webcam repo. Every CI APK (PR and master) is signed with it, so builds install over each other. |
| Distribution until release | GitHub pre-releases (one per PR) and releases (one per merge to `master`). |
| Premium until billing | Built and gated from the start. Testers (the owner and his girlfriend) get a switch to turn premium on or off for their couple. Google Play Billing is the **last** milestone. |
| Data migration | None. Fresh start. |

## Document map

| File | What it covers |
|---|---|
| `01-architecture.md` | Modules, layers, libraries, data flow, offline cache, error handling |
| `02-backend.md` | Supabase schema, row-level security, SQL functions, realtime, storage, cron, edge functions |
| `03-design-system.md` | Tokens from the mockups mapped to Compose, components, typography, motion, art, small screens |
| `04-screens.md` | Navigation map and per-screen specs with mockup references |
| `05-feed.md` | The partner feed: events, filters, "Needs you", unread, date pill |
| `06-location.md` | Location sharing and places: consent, modes, Android details |
| `07-premium.md` | Entitlements, gating, tester switch, billing later |
| `08-i18n.md` | English and German, adding Turkish, formats |
| `09-notifications.md` | FCM, channels, types, preferences, quiet hours, widget refresh |
| `10-testing.md` | Test strategy and how Claude Code sees its own work |
| `11-ci-cd.md` | Workflows, dev APKs, releases, secrets, Supabase deploys |
| `12-content.md` | Question bank and game content: format, pipeline, translation |
| `13-explore-games.md` | Explore tab and the games: types, decks, rounds, reveal, results, motion, components |

The mockups in `docs/mockups/` (open `index.html` in a browser) are the visual reference. When a mockup and a design doc disagree, the design doc wins, and the difference is recorded in `docs/progress/decisions.md`.
