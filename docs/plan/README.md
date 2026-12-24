# Implementation plan

Flove is rebuilt as a native Android app (Kotlin, Jetpack Compose) on Supabase, in 25 milestones plus M04A (solo testing, so Burak can test alone with one phone). M21 is split into M21A to M21G (music). Each milestone is one branch and one pull request, small enough to test on a phone, and leaves the app working.

Read first: `CLAUDE.md` (how to work), `docs/design/00-overview.md` (what and why), then the milestone file.

## Milestones

| # | File | One line | Burak sets up first |
|---|---|---|---|
| M00 | `M00-skeleton-and-ci.md` | Gradle project, modules, 5-tab shell, EN/DE, app icon, screenshot tests, CI dev APK | Keystore secrets, Claude Code environment |
| M01 | `M01-design-system.md` | Tokens, font, icons, all shared components, component gallery | — |
| M02 | `M02-supabase-foundation.md` | Supabase project layout, core schema + RLS + pgTAP, client wiring, Room, sync scaffold | flove-dev project + 5 secrets |
| M03 | `M03-auth.md` | Welcome, email sign-up/in with 6-digit codes, reset, Google sign-in | Google OAuth clients, Supabase auth settings |
| M04 | `M04-onboarding-and-pairing.md` | 4-step onboarding, avatar upload, invite codes and links, pairing | Storage bucket check |
| M04A | `M04a-solo-testing.md` | Flove B (second dev app for partner B), dev-only test partner bot, two APKs per PR, "Testing alone" guide | Mark your accounts as testers (section E) |
| M05 | `M05-daily-questions.md` | Today's 4 questions, reveal rule, reveal screen, threads, Home Today card | — |
| M06 | `M06-question-bank-and-premium.md` | 600+ questions EN/DE via content pipeline, premium entitlement, tester switch, DevTools, paywall shell | Mark both accounts as testers |
| M07 | `M07-push-notifications.md` | FCM, outbox, send-push function, channels, deep links, prefs, quiet hours, new-day push | Firebase project, 3 secrets, Vault secrets |
| M08 | `M08-feed.md` | Partner feed tab: filters, Needs you, unread, date pill, badge | — |
| M09 | `M09-tonight-and-rituals.md` | Tonight ritual (mood, day rating, one line), appreciations, nudges, ritual reminder | — |
| M10 | `M10-streak-and-us.md` | Shared streak with freezes, Us tab, stats, the Jar | — |
| M11 | `M11-memories.md` | Memories timeline and grid, two-sided memories, photo uploads, On this day | — |
| M12 | `M12-letters.md` | Open When letters, sealed on the server, timed and mood delivery | — |
| M13 | `M13-calendar.md` | Shared calendar, next-together countdown, reminders, birthdays and anniversary | — |
| M14 | `M14-explore-games.md` | Explore tab, game engine (decks, rounds, reveal, results snapshot), Know Me, This or That, Who's More Likely, Deep Talk Ladder, history | Optional: Explore and games backgrounds (`art/README.md`) |
| M15 | `M15-explore-games-2.md` | Same Page, Wish List, Grow Together (with the 1-week experiment), What we've learned, full history timeline | — |
| M16 | `M16-explore-extras.md` | Weekly check-in (with the experiment question), date ideas swipe and matches, What fills your cup, bucket list, repair guide | — |
| M17 | `M17-settings-and-account.md` | Settings, profile edit, day start, language, unpair, delete account, data export | — |
| M18 | `M18-widgets.md` | Four Glance widgets, push refresh, premium styles | — |
| M19 | `M19-art-and-motion.md` | Generated images in, final icon, celebrations, empty states, motion polish | Generate the remaining images (or approve Claude's) |
| M20 | `M20-location.md` | Two-partner consent, live sharing, On my way, places (geofences), map | — (free map, no key) |
| M21A | `M21a-songs.md` | Share a song with name and cover, Today's song and Song of the moment on Home with "Add current Spotify song", reactions, Our songs | — |
| M21B | `M21b-spotify-player.md` | Spotify as the player, Flove as the remote: connect once, current song, play, mini player, Play all | Spotify dashboard (I1) |
| M21C | `M21c-search-and-moments.md` | Spotify search, YouTube Music songs played in Spotify, songs on memories and letters, "Our song" | Spotify keys (I1), YouTube key if wanted (I2) |
| M21D | `M21d-hum-it.md` | Hum it: a guessing game with own recordings | — |
| M21E | `M21e-guess-the-song.md` | Guess the song from a few seconds of it, and Who sent it? | — |
| M21F | `M21f-spotify-account.md` | Listening now, recently played, songs you both play, an Our songs playlist in Spotify | Two redirect addresses (I1) |
| M21G | `M21g-listen-together.md` | Both hear the same song at the same moment | — |
| M22 | `M22-hardening.md` | Performance on the S7 Edge, baseline profile, accessibility, error handling, security review | — |
| M23 | `M23-release-prep.md` | flove-prod, Play Console internal testing, privacy policy, data safety, store listing | Play Console account, prod project |
| M24 | `M24-play-billing.md` | Google Play Billing, server verification, restore, real paywall | Play products, service account |

Order is fixed up to M08 (each needs the one before; M04A comes right after M04). M15 needs M14, and M16 needs M15. After M08, M09–M18 may be swapped if Burak asks; M19–M24 come last, **M24 is always last**. M21B comes right after M21A, because sound rests on it; M21D needs only M21A and may move; M21C needs B, M21E needs B and D, M21F needs C, M21G needs B and C.

Numbering changed on 2026-12-22 (decision D-G08): Explore and games became two milestones (M14, M15), the old M15 (Explore extras) became M16, and every later milestone moved up by one (Settings M17 … Play Billing M24). Reviews, fix prompts, decisions and code comments written before that date use the old numbers.

The music work of 2026-12-24 is M21A to M21G and not M21 onwards, so M22, M23, M24 and everything that names them keep their numbers (decision D-S11).

## How every milestone is done

1. Read the milestone file, the design docs it links, and the mockups it names.
2. Check `docs/setup/before-you-start.md` for this milestone. If a secret or setting it needs is missing, do everything that does not need it, and say clearly in the PR what is blocked.
3. Branch from the latest `master`: `mNN-short-name`.
4. Work in meaningful commits, each one compiling (`./gradlew assembleDebug` at least). Push early and open a **draft PR** titled `MNN: Title` so a dev APK exists early.
5. For UI: record screenshots, **look at them** (Read tool), fix, re-record (see `docs/design/10-testing.md`).
6. For backend: `supabase start`, `supabase db reset`, `supabase test db` locally before pushing.
7. Run `./gradlew quickCheck` before each push (formatting, detekt, the tests of the changed modules, the app compiles). CI checks the modules that use them, and runs the full `ciCheck` on the final push, without the `tests-only` label (D-210, D-341).
8. Update `docs/progress/PROGRESS.md` (status, what's done, what's left) and `docs/progress/decisions.md` (any deviation from the design docs, with the reason).
9. Fill in the PR description from `docs/prompts/pr-template.md`: summary, setup Burak must do, phone test script, screenshots note, known limits.
10. When CI is green and the description is complete, mark the PR ready for review. **Do not merge.** Burak tests the dev APK and merges.
11. Fix review comments and phone-test findings in the same PR.

## Common acceptance criteria (every milestone)

- CI green: `ciCheck`, APK published as `dev-pr-N`, Supabase job green when it ran.
- App installs over the previous build on Android 8.0 (S7 Edge) and a current Android, and starts in under 2 s on the S7 Edge (warm).
- No crash on rotation, process death (Don't keep activities) or airplane mode in the screens touched.
- Every new string in English and German; every new screen screenshotted in `modern-en` and `small-de`.
- No secrets, keys or personal data in the repo, logs or screenshots.
- New tables have RLS and pgTAP tests; new feed event types are in `docs/design/05-feed.md`.
- Docs updated when behaviour differs from them.

## Milestone file structure

Each file has: Goal, Depends on, Read first, Scope (in / out), Backend, Android, Strings, Tests, Acceptance criteria, Phone test script, Setup by Burak, Notes. "Out of scope" items must not be built early, even if easy.
