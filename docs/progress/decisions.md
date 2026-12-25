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

## Planning update: Explore and games (2026-12-22, agreed with Burak)

These use the prefix `D-G` so they can't collide with the numbers milestone PRs add at the bottom. Background: the games research report and the mockups in `docs/mockups/explore-games/` (Dec 22, 2026). Burak accepted the recommended option of all seven open decisions (G01 to G07 below record them with his extra requirements); G13 is his later call on languages.

### D-G01: The old Expo app's games are not used
Decision: Explore and its games start from `docs/design/13-explore-games.md` and `content/games/`. Nothing from the old app's games, game questions or results code is read or reused.
Why: Burak: the old app was never finished or planned correctly. Its games had 3 prompts each, copied option lists, sexual items in a deck and a consent results leak.
Instead of: porting the 14 old games (old M14 plan).

### D-G02: Replayable decks with no prompt cap, answers point to revisions
Decision: each game type has decks of prompts; a round draws 6 to 12 the couple hasn't seen. Decks have no prompt limit: Burak and his girlfriend add prompts every week (an admin panel comes later). Every edit creates a new prompt revision; a round stores the revision it showed, so answered prompts stay exactly as asked. Deck cards show "seen of total".
Why: fixed games repeat on replay; editable content must never change old rounds.
Instead of: 14 fixed games of 8 to 12 prompts; texts copied into answers.

### D-G03: Seven reshaped game types
Decision: Know Me, This or That, Who's More Likely, Deep Talk Ladder, Same Page, Wish List (non-sexual), Grow Together. Team results only, never a winner.
Why: each has a clear job backed by the research (love maps, laughter, reciprocal disclosure, shared meaning, wishes, strengths first).
Instead of: Know me, Open up, Future us, Quick sparks, Repair, Values, Closer.

### D-G04: Every type free with one deck; premium adds decks and depth
Decision: free couples play all seven types with each type's starter deck, see every result, reactions and threads, the last 10 rounds in history, the love map and counts on What we've learned, and one Grow Together check-up per calendar month. Premium adds every other deck (now and later), Grow Together any time, the full history and timeline, and everything on What we've learned. Rounds finished while premium stay readable after premium ends.
Why: paywalls on the core loop are the top complaint in similar apps; a free couple should feel the whole system.
Instead of: 5 free and 9 premium games. (The history limit of 10 rounds is our choice; Burak can change it.)

### D-G05: "What fills your cup" replaces the love languages quiz (M16)
Decision: rate seven ways of feeling loved (0 to 5), show each partner's current top 3 as a changing snapshot, retake any time. `profiles.love_language` stays unused.
Why: the evidence doesn't support one primary love language or matching types.
Instead of: 30 paired statements and one love language on profiles.

### D-G06: No 18+ deck in M14 to M16
Decision: no sexual content in any deck now. An opt-in 18+ deck (only when both turn it on, mutual-only reveal) may come later as its own decision, because it changes the Play Store content rating.
Why: Flove's content rules, and the rating.
Instead of: building it now, or ruling it out forever.

### D-G07: Grow Together ratings stay private
Decision: the four-step area ratings are never shown to the partner. Results show shared strengths (areas both rated well) and the wish each person wrote knowing it will be seen.
Why: weak spots should arrive as wishes, not as a partner's low score.
Instead of: both ratings side by side.

### D-G08: Explore and games split into M14 and M15; later milestones move up by one
Decision: M14 = engine, Explore, Know Me, This or That, Who's More Likely, Deep Talk Ladder, history. M15 = Same Page, Wish List, Grow Together, What we've learned, history timeline. The old M15 (Explore extras) is now M16, and every later milestone moved up by one: Settings M17, Widgets M18, Art and motion M19, Location M20, Soundtrack M21, Hardening M22, Release prep M23, Play Billing M24 (still last). Reviews, fix prompts, decisions and code comments written before 2026-12-22 keep the old numbers.
Why: the three sensitive game types get their own review; Burak asked for M15 and M16 docs to match.
Instead of: one large M14, or an "M14b".

### D-G09: Explore uses background images with text on top
Decision: game type cards, the type page and intro headers, deck cards and the Explore cards use background images that text overlaps (`art/README.md` → "Explore and games backgrounds", 28 images Burak generates when he likes). Until a file exists, a code-made placeholder of the same size is drawn (type colour gradients plus the animated type mark); the old card assets may decorate three deck cards. The mechanic icon set and check-in bubbles in the art list are dropped.
Why: Burak's request; placeholders keep development unblocked.
Instead of: small transparent mechanic icons, generated only in the art milestone.

### D-G10: Seed prompts reach the database through the content pipeline
Decision: `content/games/<type>/<deck>.yaml` is compiled by `build_content.py` into a forward-only content migration that CI applies (and deploys to `flove-dev`). The seed inserts new prompts and revises changed seed prompts, but never touches a prompt edited in the admin panel (`admin_edited_at`). 248 seed prompts in 14 decks, in English (D-G13), for Burak to fine-tune.
Why: one reviewable source, no manual database steps, and admin edits always win.
Instead of: seeding by hand or overwriting on every deploy.

### D-G13: Explore content is English only
Decision: game decks and prompts (titles, descriptions, prompt texts, options, hints) and the other Explore content (check-in questions, date ideas, What fills your cup, repair guide) are written, stored and shown in English only, on every phone. The app UI around them stays in English and German. An in-app translation API may translate content later, cached per immutable prompt revision (`12-content.md` §3.4); nothing for it is built now. Daily questions keep English and German.
Why: Burak (2026-12-22): keeping prompts in sync across languages while adding and editing them every week would be a nightmare.
Instead of: English and German for every prompt.

### D-G11: The comfort level of the partner is never shown
Decision: Explore and intros show only the shared level ("Together this round goes up to Personal"), never which level the partner picked.
Why: the principles say neither sees the other's choice; two mockup texts said "Deniz chose Deep" and were corrected.
Instead of: showing the partner's pick.

### D-G12: Small differences from the mockups
Decision: the free Who's More Likely deck is called "Sweet and Silly" (not the type's name); the repair guide has the mockup's five steps (not 12 cards); the Grow Together check-up has 12 area items (an item can be limited to long-distance couples); "20 new ideas next week" and "make the experiment a ritual in Tonight" are left out.
Why: clearer names and less scope; nothing Burak sees changes otherwise.
Instead of: the mockup texts as drawn.

## M00 decisions (2026-12-16)

### D-11: Versions chosen for M00 (M00, 2026-12-16)
Decision: Gradle 9.9.4, AGP 9.5.3, Kotlin 2.4.21, KSP 2.3.15, Compose BOM 2026.12.00, core-ktx 1.20.0, activity-compose 1.13.0, lifecycle 2.11.1, coroutines 1.11.0, kotlinx-serialization 1.13.0, Navigation 3 1.2.2, AppCompat 1.8.0, core-splashscreen 1.2.0, Hilt 2.61, hilt-navigation-compose 1.4.0, Robolectric 4.18.1, Roborazzi 1.82.0, Turbine 1.2.1, Spotless 8.12.0 (ktlint 1.8.0), detekt 1.23.8, material-icons-extended 1.7.8.
Why: newest stable on Google Maven / Maven Central / Gradle plugin portal on 2026-12-16. Kotlin 2.5.0 exists but 2.4.21 is the baseline known to work with AGP 9.5.3.
Instead of: detekt 2.x, which is still alpha.

### D-12: Icons are Material approximations in M00 (M00, 2026-12-16)
Decision: tab icons come from `material-icons-extended` through `FloveIcons` in `core:designsystem`; M01 replaces them with Lucide vectors and removes the dependency.
Why: the plan allows it for M00 only.

### D-13: App icon cut from the source with a fitted silhouette (M00, 2026-12-16)
Decision: `tools/icons/make_icons.py` cuts the heart out of `art/source/flove-app-icon.png` with a hand-fitted Bezier silhouette (the source has a soft shadow, so a colour-key cut is ragged), puts it on a transparent 108 dp canvas (heart 58 dp wide, inside the safe zone), and writes the `warm` gradient background, a white monochrome heart vector and the legacy mipmaps. Splash uses the same foreground.
Why: reproducible, needs only Pillow and NumPy.

### D-14: AppCompatActivity as the host activity (M00, 2026-12-16)
Decision: `MainActivity` extends `AppCompatActivity` with an AppCompat post-splash theme.
Why: `AppCompatDelegate.setApplicationLocales` (language switch in M16) only works on API 26-32 with an AppCompat activity.

### D-15: String check is a unit test in `core:testing` (M00, 2026-12-16)
Decision: `StringResourcesTest` lives in `core:testing`; the `stringResourcesCheck` task runs it and `ciCheck` includes it through `core:testing:testDebugUnitTest`. Its inputs are every module's `strings.xml`, so Gradle reruns it when strings change.
Why: no extra module needed.

### D-16: Maven Central mirror used locally in the sandbox (M00, 2026-12-16)
Decision: Maven Central rate-limited the sandbox (HTTP 429, `retry-after` about 18 h), so locally I resolved through Google's mirror `maven-central.storage.googleapis.com/maven2` with an init script in `~/.gradle/init.d` (not in the repo). The project's repositories are unchanged and CI uses Maven Central. Burak agreed to the mirror.
Why: Maven coordinates are immutable, so the artifacts are identical; this unblocked Robolectric and recording the goldens.

### D-17: Tab labels shrink to fit (M00, 2026-12-16)
Decision: `FloveTabBar` labels use `BasicText` with `autoSize` (down to 8 sp) instead of ellipsis.
Why: the `small_de` screenshot showed "Erinnerungen" cut to "Erinnerung…" at 360 dp.

### D-18: Tokens stay in the base package; ActivityType styling is extension properties (M01, 2026-12-16)
Decision: tokens live in `com.hypergrapher.flove.core.designsystem` (no `theme/` sub-package), so M00 imports keep working. `ActivityType` stays in `core:model` (pure JVM, used by NavKeys and data); `core:designsystem` adds `ActivityType.color` and `ActivityType.icon` extension properties instead of moving the enum.
Why: `core:model` must not depend on Compose; the plan's "move the enum" would break that.

### D-19: GlassSurface has no real backdrop blur (M01, 2026-12-16)
Decision: Compose cannot blur what is drawn behind a composable (`Modifier.blur` blurs the content itself). `GlassSurface`, the top bar and the tab bar use a translucent `surface` (92% on API 26 to 30, 78% on API 31+) with the white 12% border on all versions. The API is the same everywhere.
Why: a real backdrop blur needs capturing the background layer, which is costly and fragile on a Galaxy S7 Edge class device. Revisit in M18 if the look needs it.

### D-20: Plus Jakarta Sans as static instances made with fontTools (M01, 2026-12-16)
Decision: `google/fonts` only ships the variable font `PlusJakartaSans[wght].ttf`. I cut the five weights (400, 500, 600, 700, 800) into static TTFs with `fontTools.varLib.instancer` and bundled them as `res/font/plus_jakarta_sans_<weight>.ttf`. The OFL text is in `core/designsystem/LICENSES/` (a `.txt` cannot sit in `res/font`).
Why: static instances behave the same on API 26 and avoid variation-font quirks. German umlauts, ß and the Turkish letters render (see the Foundations gallery image).

### D-21: Violet button follows the mockup, not the table (M01, 2026-12-16)
Decision: `FloveButtonVariant.Violet` is violet 16% fill, violet border and light violet text (`.btn-violet` in `flove.css`), not a solid `violet` fill as the design table says. Soft likewise uses the mockup's light rose text. Added tokens `roseText`, `violetText`, `errorSoft`, `fillSoft`, `fillFaint`, `onAccent`, `roseIcon`.
Why: the mockups are the visual reference; a solid violet button fights with the rose primary.

### D-22: Token guard is a Gradle task (M01, 2026-12-16)
Decision: `designTokenCheck` (root `build.gradle.kts`, part of `ciCheck`) scans `feature/*/src/main` for `Color(0x`, `FontWeight(` and `.dp`/`.sp` literals other than 0, 1, 2 dp. A line with `// token-exception: reason` is skipped. `feature/devtools` is exempt.
Why: the simplest rule that needs no detekt plugin; plan task 8 allows it.

### D-23: Debug gallery is a second launcher icon, English-only (M01, 2026-12-16)
Decision: `feature/devtools` is a library the app pulls in with `debugImplementation`. Its `GalleryActivity` has its own launcher icon "Flove Gallery", so a debug APK shows it without code in `app`. Its demo texts are plain English strings (not in `strings.xml`) because it is never in a release build. Gallery screenshots use tall devices (`TallModern`, `TallSmall` in `core:testing`) so each section fits one image.
Why: avoids a debug-only source set and navigation hook in `app`; DevTools proper comes in M06.

### D-24: Lucide icons come from the `lucide-static` npm tarball (M01, 2026-12-16)
Decision: `tools/icons/svg_to_imagevector.py` turns the SVGs used by the mockups into `FloveIcons.kt` (about 100 icons). Raw GitHub downloads were flaky in the sandbox, so I took the SVGs from the `lucide-static` package. Newer Lucide renamed a few icons, so names follow the package (for example `more-vertical` stays as an alias file). `HeartFilled` is hand-made from the same path.
Why: one reproducible source; the ISC licence text is in `core/designsystem/LICENSES/lucide.txt`.

### D-25: Supabase CLI 3.x config and deploy commands (M02, 2026-12-16)
Decision: `supabase init` of CLI 3.6 writes `config.jsonc`; I use the classic `supabase/config.toml` the docs and `supabase.yml` expect (the CLI still reads it; `[inbucket]` became `[local_smtp]`, `auth.email.enable_signup` became `enabled`). The deploy job now runs `supabase link --project-ref` and `supabase db push --remote --password ...`, because 3.x ignores `--password` on `link` and `db push` is local by default. `supabase db lint` runs with `--schema public,private`, because pgTAP's own functions in `extensions` produce false errors.
Why: first CI deploy failed on exactly these two flags.

### D-26: `authenticated` may use the `private` schema (M02, 2026-12-16)
Decision: `02-backend.md` says `private` has no grants for `anon`/`authenticated`, but RLS policies run as the caller and call `private.my_couple_id()`. So `authenticated` gets `USAGE` on the schema and `EXECUTE` on the helpers (all `security definer`, `search_path = ''`). `private` is not in the API's exposed schemas, so none of it is callable over REST. `anon` gets nothing.
Why: the policies in the docs cannot work otherwise.

### D-27: Column whitelist for profile updates; explicit grants everywhere (M02, 2026-12-16)
Decision: Supabase grants new tables to the API roles by default. Each table revokes all from `anon`/`authenticated` and grants only what is needed. For `profiles`, `authenticated` gets `UPDATE` on a list of columns instead of a single `revoke update (is_tester)` (a column revoke does nothing while the table-level grant exists). `couples`, `couple_members`, `pair_invites`, `feed_events` are select-only for clients; writes come from the functions in M04+.
Why: safer default, and `is_tester`, `id` and timestamps can never be written by the app.

### D-28: pgTAP helpers live in `seed.sql` (M02, 2026-12-16)
Decision: `tests.create_user`, `tests.authenticate_as`, `tests.authenticate_anon`, `tests.clear_auth`, `tests.make_couple` are created by `supabase/seed.sql`, which `supabase db reset` runs locally and in CI but `db push` never applies. Test files stay plain pgTAP. Fixed-time tests call `private.couple_day_at(couple, timestamptz)` with explicit instants (the public `couple_today` just passes `now()`).
Why: simplest option that works with `supabase test db` and keeps test code out of the hosted database.

### D-29: supabase-kt 3.9.0 (M02, 2026-12-16)
Decision: `io.github.jan-tennert.supabase` 3.9.0 (BOM) with Ktor 3.6.2 (OkHttp engine). The `io.supabase` 4.x line only has `4.0.0-alpha-1`. Room 2.8.5, DataStore 1.3.0, WorkManager 2.12.0 were already the newest stable. WorkManager and Hilt-Work are in the catalog but not used before M07; no dependency was added to a module that does not use it.
Why: newest stable, as the architecture doc asks.

### D-30: Seams for testing (M02, 2026-12-16)
Decision: repositories talk to thin interfaces (`AuthDataSource`, `ProfileDataSource`, `CoupleDataSource`, `FeedDataSource`, `RealtimeDataSource`) with Supabase implementations in `core/network` and fakes in `core/testing`. `RealtimeManager` depends on two tiny interfaces (`CurrentCouple`, `SyncTarget`) so its open/close and backoff rules are tested with virtual time and no Room. `SyncDispatcher` takes its per-event-type actions from a Hilt multibinding (`@IntoMap @StringKey`), empty for now. A failed token refresh at start (offline) keeps the user signed in. Sign-out wipes Room first, then calls the server.
Why: the design asks for fakes; Room flows emit on their own threads, which made time-based tests flaky.

### D-31: The hosted Supabase project is named `flove`, database "production" (M02, 2026-12-16)
Decision: Burak created one project called `flove` whose database is called "production", not a separate `flove-dev`. The docs and CI call it "flove-dev"; CI only needs the ref, so nothing changes in the pipeline. Consequence: until M22 creates a separate prod project, every PR's migrations land in the same database that will later hold real data. I keep every migration additive and forward-only (already a rule), and tests never write to it.
Why: recorded so a later "flove-prod" step (M22) does not assume two projects already exist.

### D-32: CI dev APKs include the component gallery (M02, 2026-12-16)
Decision: the APK on each PR is a release build, which does not contain `debugImplementation` code, so the M01 gallery was unreachable from it. `app/build.gradle.kts` now adds `feature:devtools` to release builds when `FLOVE_DEV_TOOLS=true`; `android.yml` sets it for every CI build. The launcher shows a second icon "Flove Gallery". Remove the variable before the Play build (M22).
Why: Burak installs the CI APK and wants to look at the gallery.

(D-25 addendum) CLI 3.x also asks for confirmation before changing a project whose database is labelled "production" and refuses in CI without a terminal, so the deploy step passes `--yes`. This is the flove project Burak set up for CI deploys (D-31); migrations are additive and forward-only.

### D-33: Branch name `m03-auth` (M03, 2026-12-16)
Decision: the milestone file names the branch `m03-auth`, so that is used, not `m03-sign-in`. PR title stays `M03: Sign-in`.
Why: CLAUDE.md says branch names are in each milestone file.

### D-34: Password recovery stays on the auth flow until the new password is saved (M03, 2026-12-16)
Decision: a correct recovery code signs the user in, which would send the app to the signed-in screen. `AuthRepository.passwordResetInProgress` is set before the code is verified; while it is true, routing treats a signed-in user as signed-out (the auth flow and its back stack stay), and the flow shows NewPassword. Leaving NewPassword signs out again.
Why: otherwise the user would be signed in without having chosen a password, and the screen would vanish.

### D-35: Google sign-in is optional at build time (M03, 2026-12-16)
Decision: `GOOGLE_WEB_CLIENT_ID` is a build value like the Supabase keys. If it is empty the Google button is shown disabled with an explanation; nothing else changes. Credential Manager (`androidx.credentials` 1.6.0 and `googleid` 1.2.1) are the only new dependencies, both required by the design.
Why: CLAUDE.md says missing secrets must not break the build or the app.

### D-36: Existing-email sign-up and unconfirmed email (M03, 2026-12-16)
Decision: Supabase returns a user without identities (no error) when an email is already registered; the data source turns that into `EmailInUse`. Signing in with an unconfirmed email resends the code and opens the code screen. Extra `FLOVE:` codes for these cases exist so fakes and tests can raise them.
Why: avoids a silent dead end after "Create account".

### D-37: Placeholder after sign-in replaces the M02 placeholder (M03, 2026-12-16)
Decision: signed-in users see "Onboarding comes next" with a sign-out button until M04; `MainTabs` stays in the app but is not shown. The "Sign-in comes next" screen, its strings and screenshots are removed.
Why: M04 adds onboarding and pairing; the five tabs are only for paired users.

### D-38: Invite failures are returned, not raised (M04, 2026-12-17)
Decision: `preview_invite` / `accept_invite` return `{"error": "INVITE_INVALID|INVITE_EXPIRED|INVITE_USED"}` for wrong codes; `TOO_MANY_ATTEMPTS`, `OWN_INVITE` and `ALREADY_PAIRED` are raised as `FLOVE:` errors. Ten failed tries per user and hour.
Why: a raised error rolls back the transaction, which would also roll back the failed-attempt row and make the rate limit useless.

### D-39: Separate `avatars` bucket (M04, 2026-12-17)
Decision: avatars live in `avatars` (2 MiB, `{user_id}/{uuid}.webp`), shared media in `couple-media` (20 MiB), as the milestone file says (the architecture doc mentions one bucket). An avatar is readable by its owner, the partner, and anyone while the owner has an open invite (`private.has_open_invite`), so the joiner sees the inviter's photo in the preview.

### D-40: `onboarding_step` is the step to show (M04, 2026-12-17)
Decision: 0 Name, 1 Photo, 2 Start date, 3 Pair, 4 done. The server only moves it forward (`greatest`); `accept_invite` sets both users to at least 4. Step 4 embeds the pairing pane and has no "later" button: an unpaired user lands on pairing anyway.

### D-41: Routing order (M04, 2026-12-17)
Decision: paired goes to Main; no profile yet shows Loading or a retry screen; step below 4 shows Onboarding; otherwise Pairing, but only once the server confirmed there is no couple (avoids flashing Pairing for a paired user on a cold start).

### D-42: Deferred from the milestone (M04, 2026-12-17)
Decision: no camera button (Photo Picker only) and no birthday field; both go to M13/M16 where they have a use.

### D-43: Invite link is a custom scheme (M04, 2026-12-17)
Decision: `flove://invite/{code}`. Some messengers do not make it tappable; the code can always be typed. An https link comes with M22.

### D-44: New dependencies (M04, 2026-12-17)
Decision: Coil 3.7.0 (image loading for avatars, signed URLs cached by storage path) and `androidx.exifinterface` 1.4.2 (rotate photos before cropping). WorkManager 2.12.0 (already in the design) uploads the avatar with a manual worker factory, no hilt-work.
Why: avatars need an image loader and EXIF handling; the upload must survive process death.

### D-45: Avatar pipeline (M04, 2026-12-17)
Decision: downsample, EXIF-rotate, centre-crop square, at most 1024 px, WebP quality 80. The upload is idempotent (path from the file name) and deletes the old object after the profile update. Robolectric has no WebP encoder, so tests see PNG bytes.

### D-46: Room v2 without a migration test (M04, 2026-12-17)
Decision: `profiles.togetherSince` is added by `MIGRATION_1_2` (`ALTER TABLE ... ADD COLUMN`); the v2 schema is committed. There is no automated migration test yet; it is a single nullable column.

### D-47: M04A inserted after M04 (2026-12-17)
Decision: a new milestone **M04A** (solo testing: Flove B and the test partner bot) comes right after M04. It is lettered, not numbered, so M05 to M23 and every cross-reference keep their numbers. Setup section E (testers) is needed from M04A instead of M06; the later milestones that add partner features each get a "Test partner bot" note.
Why: Burak tests alone with one phone and no emulator, and M05 onward is where two-person features start.

### D-48: Bot logic runs in Postgres, not in an Edge Function (M04A plan, 2026-12-17)
Decision: the test partner functions are `security definer` SQL functions gated by `private.require_tester()`; they act as the bot by setting the request identity and calling the same public functions the app calls. No service role key reaches the app, and nothing new is deployed besides migrations.
Why: smallest trusted surface, same RLS and validation as a real partner, covered by pgTAP.

### D-49: One global Dev button instead of a Home overflow menu (M04A, 2026-12-17)
*Replaced by D-340 (phone test 2026-12-23): no floating button; Settings → Developer.*

Decision: the entry to the Test partner screen is a small "Dev" button drawn over every screen of dev builds (via the `DevToolsEntry` multibinding), shown only when the server accepts the account as a tester. The plan said "Home overflow", but an unpaired tester never sees Home, and creating the pairing is the bot's first job.
Why: it must be reachable from onboarding and pairing too. M06 moves the screen into DevTools, M16 into Settings.

### D-50: Tester check is the server's answer (M04A, 2026-12-17)
*Changed by review phone test M2 (2026-12-24): DevTools opens for an account whose stored profile says tester, also when the server can't be asked; the Test partner page then says why it is missing. The server still decides what a tester may do.*

Decision: the app does not store `is_tester`; it asks `dev_partner_status` once per sign-in and shows the Dev button only when the call succeeds. A refusal hides everything, a network error keeps it hidden until the next try.
Why: no Room schema change, and the server stays the only judge of who is a tester.

### D-51: Flove B is a build type, not a flavor (M04A, 2026-12-17)
Decision: `partnerB` (`initWith(release)`, `matchingFallbacks release`) in `:app`, so library modules, tests and `ciCheck` are unchanged. The gallery's launcher label is a manifest placeholder (`Flove Gallery` / `Flove B Gallery`). Only legacy PNG launcher icons exist in the project (no adaptive icon since M00), so Flove B ships the same kind.
Why: smallest change; no flavor dimension to touch every task name.

### D-52: The test partner can be a real tester account

Two registered accounts that are both testers and paired with each other can run the bot actions on each other. The
server picks the actor with `private.dev_actor`: my active partner when that account is a tester, else my bot.
"Remove" unpairs a real partner (both accounts stay) and deletes only a bot. Found in the first phone test, where the
two accounts could not use the screen because it only knew bot accounts. Migration `20261217120000`.

### D-53: `get_today_set` carries the progress flags (M05, 2026-12-18)
Decision: each item of `get_today_set()` has `mine` and `theirs` booleans, so there is no separate `today_progress()` RPC. Partner answers stay hidden by RLS until I answered the same question; only the flag is visible.
Why: one call feeds the Questions screen and the Home card, and the flag leaks nothing the partner's "answered" feed event does not.

### D-54: Thread subject is `daily_set_items.id` (M05)
Decision: `daily_set_items` got its own `id`; `thread_messages.subject_id` and `reads` use it. `private.can_read_thread` allows a question thread only after I answered it; other subject types stay false until their milestone replaces the function.
Why: a question text can repeat across days, an item cannot.

### D-55: Question catalog is not readable through the API (M05)
Decision: `questions`, `question_texts` and the sets have RLS on and no select grant; the app only sees them through `get_today_set`. Answers are editable until the partner has answered (`ALREADY_ANSWERED` after), sets older than yesterday refuse answers (`EXPIRED`).
Why: nobody can browse upcoming questions; the rules live in one place.

### D-56: No `reads` table in Room (M05)
Decision: reads are server-only; the app calls `mark_read` when a thread opens. Room goes to v3 (`MIGRATION_2_3`, new tables for sets, items, answers, messages) without a migration test, like D-46.
Why: unread counts come with M07; nothing needs reads locally yet.

### D-57: Content as YAML, compiled by `tools/content/build_content.py` (M06)
Decision: packs live in `content/questions/*.yaml` (EN + DE per question); the script validates them and writes idempotent upserts into a new `*_content_vN.sql` migration, plus `content/.manifest.json`. CI runs the script tests and `--check` (fails on unsynced content or hand-edited migrations). A published key is never deleted, only `active: false`.
Why: forward-only migrations stay generated, reviewable and repeatable; the M05 starter questions keep their keys.

### D-58: `PremiumRepository` in `core:data`, UI in `core:premium` (M06)
Decision: the repository needs the couple and dev-partner repositories, and `core:testing` depends on `core:data`; putting it in `core:premium` would create a cycle. `core:premium` holds only `PremiumGate`, `LimitReachedSheet` and the feature list.
Why: avoids the dependency cycle without a new module for one class.

### D-59: `set_test_premium(enabled)` and `question_history(before_day, max_sets)` (M06)
Decision: parameter named `enabled` (`on` is reserved in SQL); history returns only past days (before the couple's today) where both answered, newest first, `PREMIUM_REQUIRED` for free couples, limit capped at 60. Test premium never overwrites a Play subscription and emits `premium_changed`.
Why: matches the premium rules in `07-premium.md` with the server as the only judge.

### D-60: The Dev button opens DevTools (M06, extends D-49)
*Replaced by D-340 (phone test 2026-12-23): no floating button; Settings → Developer.*

Decision: the debug-only Dev button (now top-start, so it does not meet the Home menu) opens DevTools: test premium switch, Test partner, component gallery, app info, logs. Home gets a small overflow menu with "Premium" for everybody until Settings (M16).
Why: DevTools was the plan for M06; testers keep one entry point.

### D-61: "Show onboarding again" is not in DevTools (M06)
Decision: omitted. Re-running onboarding for a paired account ends in `ALREADY_PAIRED`; it comes back in M16 together with account tools.
Why: a button that always fails helps nobody.

### D-62: The bot needs no premium action (M06)
Decision: premium follows the couple, so the bot has nothing to act. The pgTAP case `060_premium` checks that the partner sees premium after `set_test_premium`.
Why: matches the M04A note in the M06 plan.

### D-63: No Room schema change for history (M06)
Decision: the history is fetched on demand through `question_history` and held in the view model, not cached. Room stays at v3.
Why: it is a premium-only, rarely opened list.

### D-64: Limit sheet content is tested without the dialog (M06)
Decision: `LimitReachedSheet` wraps `LimitReachedBody`; screenshots and tests use the body, because a dialog window cannot be captured by Roborazzi. The `030_questions` pgTAP catalog checks were loosened to `>= 600` questions.
Why: content moves with every question pack; exact counts would fail each new migration.

## Review 2026-12-17 (fix PR)

### D-65: Dev tools are gated by a server setting (M5)
Decision: `private.require_tester()` also needs the row `('environment', 'dev')` in `private.settings`. The row is not in any migration; `supabase/seed.sql` adds it for local resets, and Burak inserts it once on the hosted dev project (one line in `docs/setup/before-you-start.md`, section E). Until then the Dev button, Test partner and the test premium switch answer `FORBIDDEN`.
Why: a tester flag alone would let the bot and test premium work on production; the setting lives outside the migrations, so a production database never gets it by accident.

### D-66: A partner whose couple ended still sees the `ended` update for 7 days (M4)
Decision: `couples_select_member` uses `private.is_my_couple(id)`: member with `left_at is null`, or who left within 7 days. The ex-partner's open channel therefore receives the update and the app shows "not paired" without waiting for a restart. The 020 test "ended couple is invisible" now checks that no couple is *active*.
Why: otherwise the update is filtered out by RLS and the other phone stays on Home until it refreshes.

### D-67: One view-model store per signed-in account (H3)
Decision: `SessionScope` (app module) gives every account its own `ViewModelStore`, keyed by user id (or "out:n" while signed out), so onboarding, pairing and auth view models never outlive an account. `SessionRepository` wipes the Room cache when the session ends or another user id signs in, and keeps a tapped invite link. `cacheOwner` in DataStore survives `clearUserData`.
Why: the old cache and view models were only cleared by an explicit sign-out.

### D-68: Couple row filtered with `currentFor`, not a schema change (H2/M8)
Decision: Room keeps the `couples` table as is; `CoupleDao.replace` swaps the row in one transaction and `clearCoupleScoped` removes feed, thread, answers, items, sets and other profiles when the couple changes. Reads use `currentFor(me)`.
Why: avoids a Room migration for a problem the transaction already solves.

### D-69: Feed timestamps in microseconds, Room version 4 (M11)
Decision: `FeedEventEntity.createdAt` is epoch microseconds; `MIGRATION_3_4` empties the feed cache (it is rebuilt from the server). Paging uses the new `feed_page(before_ts, before_id, page_size)` RPC ordered by `(created_at, id)`; catch-up pages backwards (max 5 pages) until it meets a cached event.
Why: two events of one transaction share `created_at`, and milliseconds lost precision, so paging dropped or repeated events.

### D-70: `androidx.room:room-testing` added (L15)
Decision: test-only dependency for `MigrationTest`, which upgrades from schema 1 through 4 against the exported JSON schemas.
Why: the review found schemas exported but no migration test.

### D-71: Realtime catch-up on every (re)join, batched signals (M7/M9)
Decision: the data source emits `RealtimeSignal.Subscribed` whenever the channel reports SUBSCRIBED (also after supabase-kt rejoins by itself); the dispatcher then refreshes couple, feed and every sync action once. Subscribing has a 15 s timeout. Signals arriving within 300 ms are handled as one batch, and `premium_changed` refreshes the couple once (`CoupleSyncAction`).
Why: a silent rejoin used to leave the phone out of date.

### D-72: `get_my_couple()` replaces three calls (M10)
Decision: one RPC returns the couple, partner id and partner profile as JSON. The client falls back to a profile fetch if the profile is missing.
Why: fewer round trips and no half-updated state between the calls.

### D-73: Tab back stacks stay in the displayed list (M12, confirmed)
Decision: `TabNavigator.displayStack` lists the hidden tabs' stacks first and the selected tab's stack last. A Compose test (`TabSwitchTest`) failed before the change: switching tabs cleared the other tab's view model (Navigation 3 treats entries missing from the list as popped).
Why: Home no longer reloads and loses its scroll state on every tab switch.

### D-74: CI runs Gradle twice, not once (M22/M23)
Decision: `ciCheck` runs without any secret; a second step decodes the keystore, assembles the APKs with the signing secrets and deletes the keystore. The daemon is no longer disabled.
Why: the review asked for one invocation (M22) and for signing secrets only in the signing step (M23); both together need two. Third-party actions (`gradle/actions`, `denoland/setup-deno`, `supabase/setup-cli`) are not pinned by SHA: the sandbox cannot resolve commit hashes (GitHub access is limited to this repository). Dependabot for `github-actions` is the suggested follow-up.

### D-75: Supabase CLI pinned; already-deployed migrations may not change (M21)
Decision: `SUPABASE_CLI_VERSION` is pinned in `supabase.yml`, and a PR step fails when a migration that exists on the base branch is edited, renamed or deleted. A migration added earlier in the *same* PR and edited later is not detected (CI has no list of what the hosted database has applied), so the rule in CLAUDE.md stays: never edit a pushed migration.

### D-76: Unfixed review items are tracked, not forgotten
Decision: the items listed under "Review 2026-12-17" in `PROGRESS.md` were not changed in this PR, each with the milestone that should pick it up.

### D-77: Firebase started in code from the google-services.json values (M07)
Decision: the app does not apply the google-services Gradle plugin. `app/build.gradle.kts` reads `app/google-services.json` (not in the repository) into BuildConfig fields `FCM_APP_ID`, `FCM_API_KEY`, `FCM_PROJECT_ID`, `FCM_SENDER_ID` for `com.hypergrapher.flove` and `com.hypergrapher.flove.b`, and `FirebaseSetup` configures Firebase Messaging from them at start. A missing file or a missing client entry leaves the values empty, and push shows as "not configured".
Why: the plugin fails the build when the file has no client for a package, so a missing `.b` entry would break the Flove B build. Missing secrets must not break the build (CLAUDE.md).

### D-78: Sync worker is not expedited (M07)
Decision: `SyncWorker` runs as a normal one-time WorkManager request after each push.
Why: an expedited request below Android 12 needs a visible foreground notification, which a data push must not show.

### D-79: Maven Central requests go through Google's mirror in the sandbox (M07)
Decision: on Burak's instruction, Gradle in the sandbox resolves Maven Central through `maven-central.storage.googleapis.com/maven2`, set by an init script in `~/.gradle/init.d/maven-mirror.gradle` (not in the repository). Maven Central returned HTTP 429 for Robolectric (`nativeruntime-dist-compat`), which blocked every Robolectric test. The repository still names Maven Central and CI uses it. This is the same mirror as D-16.
Why: the artifacts are identical, and the Robolectric tests (`PushRepositoryTest`, the DevTools tests and the screenshot tests) could not run without it.

### D-80: push retries end, expiry six hours (review M07 H1)
A push row is posted at most six times (the first post plus the five backoff steps of `push.ts`), counted in `notification_outbox.posts`, and expires six hours after creation (`skipped`, `EXPIRED`). A stalled `sending` claim counts as one failed try and follows the same backoff. Six hours keeps today's "New questions are here" and answer pushes useful, and stops old backlog from flooding the phones once a broken setup is fixed. Migration 20261223100000; pgTAP 081; Deno `db_test.ts`.

### D-81: token registration in the app scope, failed registrations retried by WorkManager (review M07 M1, M2)
A refreshed FCM token is registered in the application scope, because Firebase stops the messaging service as soon as `onNewToken` returns. A failed registration is queued as unique work `push-token-register` (network constraint, exponential backoff from 30 s). The worker is created by a `PushWorkerFactory` delegated from the app's WorkManager configuration.

### D-82: dev "New questions are here" button and the server device count (review M07 L10, M6)
`dev_new_day_now()` is tester-only and dev-only (`private.require_tester`, the `environment = dev` setting), and emits the same `new_day` event the daily job emits, at most once per couple day. DevTools shows the device count from `push_tokens` (RLS, own rows) next to the phone's own token row.

### D-83: `tests-only` PR label skips the APK build during a milestone
A pull request with the label `tests-only` runs the checks (`ciCheck`, screenshot tests) but builds, collects and publishes no APK, and the report says so. This keeps small steps fast. Removing the label on the final push builds the dev APK for the phone test, which the milestone's definition of done still requires. The label is read in `release.yml` (`meta`), passed to `android.yml` as the input `build_apk`, and `labeled`/`unlabeled` events re-run the PR. Source: Burak, on PR #15.

### D-84: "New activity" pill at the bottom, and respond_pending reuses the bot's two response actions
The "New activity" pill appears above the tab bar (bottom centre), not under the top bar, so it doesn't collide with the date pill. It shows only when rows arrive at the top while the list is scrolled down, and tapping it scrolls to the top. The design docs don't fix its position. `respond_pending` on the Test partner bot runs `answer_daily` (answers the open questions) and then `react` (one reply in each revealed thread), and returns both counts. It reuses the actions from M05 instead of copying their logic. It is always enabled on the screen, so the list of pending actions for "Do everything pending" is unchanged.


### D-85: M08 items deferred to a follow-up PR
Paging 3 with a RemoteMediator, and read state synced from the server to other phones, are not in this PR. The feed shows the newest 200 events cached on this phone, and read marks stay on this phone (the RPCs exist, but nothing pulls them back). Both change how the data is loaded, so they get their own PR and their own review. The screenshot and ViewModel tests for the feed are also still to do.

### D-86: Needs you for a partner's answer lasts two couple days and needs a known open item (review M08 H2)
A `question_answered` row is Needs you only when its day is the couple's today or yesterday (the server refuses older answers with `FLOVE:EXPIRED`) and its daily item is on this phone and still open: the item's own `mine` flag is false and there is no answer of mine in Room. An item that is not cached is not Needs you; the feed fetches the set of any missing item of today or yesterday by id (`get_daily_set_of_item`, new migration 20261225100000). Older rows keep their read state and stay in the list.

### D-87: One couple-day helper (review M08 M2)
`CoupleDay.today(now, zone, dayStartMinutes)` in `core:model` is the couple's today (zone and `day_start` of the couple row). The feed uses it for the Needs you window, the Today/Week/Month ranges and the day headers. The shared feed flow checks it every minute. Home still uses its own calculation and moves to the helper in the next milestone that touches it.

### D-88: Read marks are kept as unsent until the server has them (review M08 M6)
Room `feed_reads` has a `synced` column (migration 5 to 6; marks written before it count as unsent). Every `markRead` call and every feed refresh sends all unsent ids in batches of at most 500 and stops at the first failure. "Mark all read" marks locally at once, shows Undo for six seconds and only then calls `mark_all_feed_read`; Undo removes the local marks. No WorkManager job: the next call is enough for a read mark, and the app syncs on every open.

### D-89: Reading a question reads its feed rows, and a missing question is fetched (review M08 M1, H3)
`mark_read('question', item)` also inserts `feed_reads` for the couple's `question_answered` and `thread_message` events about that item (migration 20261225100000), and the Reveal screen marks the same rows read in Room. Reveal fetches an item that is not cached with `get_daily_set_of_item`; `NOT_FOUND` shows "This question is no longer available" with a back button, other failures a retry button.

### D-90: One shared feed flow (review M08 M8)
`FeedRepository.feed` is a `StateFlow<FeedSnapshot?>` in the application scope (`WhileSubscribed`), read by the Feed screen and the tab badge. The event window is 200 events; read marks and daily items are queried only for events in the window; the row's question text comes from `daily_items`. The payload JSON is still parsed per rebuild but only for answer events (a small `runCatching` on a few hundred bytes); a cache keyed by event id was not needed.

### D-91: `questions_completed` is shared, `premium_changed` has its own text (review M08 L1, L8)
"You both finished the daily questions" shows even with "Include mine" off and is never unread for whoever completed the set. `premium_changed` reads "Your Premium plan changed". Row texts have no "today", names and question titles are bold (review M08 M3).

### D-92: Plan line for the test partner changed instead of the bot (review M08 L2)
`respond_pending` is not part of `dev_partner_do_everything` (D-84): the button is on its own on the Test partner screen, because "do everything" is for the day's flow and `respond_pending` repeats actions the bot already does. `docs/plan/M08-feed.md` now says so.

### D-93: Infinite transitions off screen (review M08 L5) move to M18
`floaty` and `SkeletonBox` keep their transitions while composed; they stand still with animations off. Stopping them off screen belongs with the motion work in M18, where they are used for real art.

### D-94: Ritual reminder is off until the user switches it on (M09)
The milestone asks for a default of 21:00 and an off option. The server only sends reminders for a saved time, and existing rows have none, so a 21:00 default would need a backfill. Instead the switch starts off, and switching it on saves 21:00, which the user can change. New users get no reminder unless they opt in. Asked in the PR whether the default should be on for everyone.

### D-95: Partner mood card uses "Ask how they are" (M09)
*Replaced by D-107 (review 2026-12-19): the button asks the partner to share a feeling; it no longer nudges.*

The milestone names this button, which sends a nudge. The mockup shows Hug and Mine, which need the Jar (M10) and are not in M09.

### D-96: Mood note is not shown in the UI (M09)
*Still true. The mood-with-rating part of the mockup is replaced by D-105.*

The mockup has no note field. The backend accepts a note up to 280 characters, the UI limit is 140 (`RitualLimits.MOOD_NOTE_MAX`), and nothing in M09 sends one.

### D-97: Appreciations and nudges count per couple day (M09)
Both are counted by the couple's day (the couple's time zone and day start, `private.couple_day_at`), the same day the ritual uses. Limits are 5 free appreciations and 20 nudges a day, with a 30-second gap between nudges (`nudge_pace`).

### D-98: Appreciation push opens Home until the Jar exists (M09)
`appreciation_sent` links to Home. It moves to the Jar in M10.

### D-99: Ritual reminder ignores the type switches (M09)
The reminder is opt-in through its own time setting, so the "reminders" type switch does not control it. It is sent only when the user has not rated the couple's day yet.

### D-100: Partner rating blur uses empty hearts while locked (M09)
The server withholds the partner's rating until both have rated, so the locked panel draws empty hearts and blurs them. Android below 12 (API 31) has no blur, so it shows a locked strip with the time instead.

### D-101: Tonight is an entry above Home and Needs-you (M09)
Tonight opens from the Home card, the hero heart's notifications, and the `flove://open/tonight` link. It is a pushed screen with a back button, not a tab.

### D-102: The tab bar is hidden on pushed screens (M09 review H1)
`docs/design/04-screens.md` §1 says the tab bar shows only on the four tab roots. `TabNavigator.showsTabBar` is true while the current tab's stack has one entry; `MainShell` slides the bar out otherwise. Pushed screens (Tonight, Reveal, Questions, Premium, Notification settings, History) use `navigationBarsPadding()` plus `s8` at the bottom, not `FloveTabBarDefaults.contentBottomPadding`. Reason: every pushed screen had a sticky action or last row under the bar, which the isolated screenshots could not show. Shell screenshots (`DetailInShellScreenshotTest`) with system-bar insets and a layout check (`assertNotUnderTabBar`, `assertLastContentClearOfTabBar`) now guard it. Robolectric did apply the insets (status 24 dp, navigation 48 dp), so the check is meaningful.

### D-103: The ritual reminder window is 60 minutes after the reminder moment (M09 review M2)
`private.send_ritual_reminders(p_now)` sends when the latest occurrence of the user's reminder time (in the user's time zone) has passed and is less than 60 minutes old, once per user and couple day (dedupe key). The old 15-minute window skipped reminders after 23:45 and after a late cron run. A reminder therefore arrives within 15 minutes of its time on the normal schedule, and up to 60 minutes late after an outage. The filter is in the SQL query.

### D-104: The appreciation text travels in the feed payload (M09 review M4)
`appreciation_sent` events carry `{"body": ...}` so the recipient reads it in the feed, where "Heart it" calls `heart_appreciation`. Both partners can read the event anyway (RLS is per couple), so this exposes nothing new. The push says "Open your feed to read it" until the Jar (M10) exists. `mood_set` events created by `rate_day` carry `with_rating` and send no push of their own (the `day_rated` push covers it).

### D-105: Feelings are separate from Rate the day (M09 review 2026-12-19)
Burak asked for a way to share how he feels at any time of day, with no link to the evening rating. Tonight has two steps (rate, one line) and sends no mood; `rate_day` keeps its signature but ignores `p_mood`, writes no `moods` row and emits no `mood_set`. This replaces the mood step of `07-tonight.html`, of `00-overview.md` and the mood part of D-96. Moods are shared from Home.

### D-106: A feeling expires after 12 hours or at the end of the couple day (M09 review 2026-12-19)
The old app counted a feeling for 12 hours. A feeling is active until the earlier of `created_at + 12 hours` and the next couple day start (`private.active_feeling`, `feelings_state().expires_at`). The phone drops it at that moment without a refresh (a timer in `RitualsRepository.activeFeelings`). "Stop sharing" ends it at once and sets `cleared_at`. The feed keeps every `mood_set`. Both numbers are in one place if Burak wants other values.

### D-107: Share mine and Ask how they are on the partner card (M09 review 2026-12-19)
Replaces D-95. The partner card has two buttons: Share mine (opens the feeling sheet) and Ask how they are (`ask_feeling()`: one push "wants to know how you're feeling", at most once an hour per sender, `FLOVE:LIMIT_REACHED:ask_pace`). The hero heart and the Thinking of you card keep the nudge. The ask opens `flove://open/feeling`: Home with the sheet open. A `feeling_asked` row is Needs you until I share a feeling after it, for 12 hours at most.

### D-108: One sentence per mood for the push, the card and the feed (M09 review 2026-12-19)
"Is feeling" plus a label does not work for "Miss you" or "Can't sleep", nor in German. `feeling_sentence_<mood>` (12 strings, EN and DE, in `core:designsystem` next to the labels, `Mood.sentence`) is used for the push title ("Deniz is feeling tired"), the Home card and the feed row. The server sends the mood key in the push arguments; an unknown key falls back to "shared how they feel". The toast after sharing is the generic "Deniz can see how you feel".

### D-109: Streak days: both acted, or a freeze, or missed (M10)
A couple day counts when both partners answered a daily question or rated the day (game turns join in M14). A day that ends without that is frozen when it follows a running streak and a freeze is left (the freeze is spent), otherwise missed and the streak resets. The rule lives in `private.settle_streak` (migration 20261229100000); `02-backend.md` §4.6 says the same. A late answer reopens a settled day and refunds a frozen day's freeze.

### D-110: Freezes refill per ISO week, one free and two premium (M10)
`couple_streaks.freeze_week` records the ISO week of the last refill; the refill happens when the first day of a new week is settled, so a couple that stops using the app still gets its freezes back on return. `07-premium.md` gives the numbers; the phone shows "1 freeze left" for free and "2" for premium.

### D-111: Settling runs on activity and every 15 minutes (M10)
A new answer or rating settles the days it completes at once, so Home and Us show the result without waiting. The `streak-close-days` cron (every 15 minutes) settles the days whose couple day has just ended, for couples that did nothing. Both use the same function, so a day is settled once.

### D-112: Milestones fire once per run, with a generic push (M10)
Milestones are 7, 30, 100 and 365 days; each fires once per run (`couple_streaks.milestone`). The push text is generic ("Your streak is growing", open Us) because the push arguments carry no actor when the cron settles a day. The feed row carries the day count, and the phone reads it from the feed. `streak_milestone` is in the switchable push types and the channel is the partner channel.

### D-113: Us counts are all-time: "Together so far" (M10)
The mockup labels the stats "This week". The counts are all-time (`couple_stats()`), and a weekly version would need a second RPC and a week boundary the app does not have yet, so the label says "Together so far". "Things done together" is questions revealed plus days rated together; "answers matched" is matched out of compared.

### D-114: The heart burst plays once per milestone, remembered on the phone (M10)
The heart burst on Home plays when a new milestone event arrives while the app runs, and on the first open after one. The phone stores the id of the last celebrated milestone event in DataStore (`celebrated_streak_event`), so the same milestone never plays twice on this phone. Clearing user data clears it. The first ever milestone on a phone plays once, even if it happened earlier.

### D-115: The Test partner has no M10 action (M10)
The M10 plan mentions an "available from M10" bot button. The bot already moves the streak through the answers and ratings it sends, so no new `DevPartnerActions` entry exists. The "do everything" action settles today, which the pgTAP suite checks (`089_streak_bot.test.sql`).

### D-116: The Jar lists up to 200 notes, newest first (M10)
`RitualsDataSource.appreciations(limit = 200)`. The count shown on the Jar and the Us tile comes from `couple_stats().notes_in_jar`, so it is right beyond 200 even though the grid is capped. A couple that passes 200 notes sees the newest 200 until paging is added.

### D-117: Settings on Us opens notification settings until M16 (M10)
The Us "Settings" tile opens the notification settings, the only settings screen that exists. The German tile reads "Optionen" with the hint "Mitteilungen" so that the three tiles fit the S7 Edge width without clipping.

### D-118: German freeze wording keeps "Freeze" (M10)
"Freeze" stays as the German term, as the mockup and the German design copy use it ("Zwei Freezes pro Woche", "1 Freeze übrig"). The streak itself is "Serie" and the Us tab is "Wir" in the navigation labels already in use.

### D-119: Branch name for M10 (session note)
The session named `m08-feed` as the working branch, but M08 and M09 are merged, so M10 runs on `m10-streak-us` as `CLAUDE.md` names it.

### D-120: Local database checks stand in for `supabase db reset` (M10 environment note)
Docker is not available in this sandbox. The pgTAP suite ran on a local Postgres 16 with stub `pg_cron`, `pg_net` and Vault extensions and a shim for the Supabase roles and schemas: all 541 assertions passed (including the 42 in `070_streak`). The real `supabase db reset` and `supabase test db` run in CI, and the PR says so.

### D-121: The streak run is stored, `streak_days` is kept whole (M10 review H1)
`couple_streaks.run_start` is the first day of the current run; `current` is `day - run_start + 1`, so the count does not depend on how many rows are kept. `streak_days` is no longer trimmed (one row per couple per day, about 365 a year); only `couple_activity` keeps its 60-day cleanup. A missed day clears `run_start`. A late answer that turns a missed day into done clears it too, and the next settle walks the rows once with `streak_run_ending` and stores the run again. `longest` is `greatest(longest, best run settled, current)`. Migration `20261230100000_streak_review_fixes.sql` (the first migration is deployed and stays as it was); existing couples get `run_start` from `last_day - current + 1`.

### D-122: A milestone belongs to a run (M10 review M1)
`couple_streaks.milestone_run_start` is the run a milestone was announced for. A settle resets `milestone` only when the run starts after that day. A repaired run (a late answer fills the day that broke it) starts on the same day and keeps its milestone, so it is not announced twice, and a run that merges backwards keeps it too. A genuinely later run starts again at 0 and announces 7, 30, 100 and 365 again.

### D-123: The cron settles only couples with an open day, one by one (M10 review M2)
`private.streak_open(couple, now)` is true when a couple day within the last 30 has no outcome. `close_streak_days` loops over those couples only, each in its own sub-transaction (`begin ... exception when others`, a `raise warning`), so one failing couple does not stop the rest and the 95 quiet runs a day take no lock. The locks of the couples that are settled are held until the run ends (pg_cron runs one statement as one transaction); that is short because few couples have an open day at once. A procedure that commits per couple is not used: `exception` blocks and `commit` do not mix, and the cheap test removes the cost it would save.

### D-124: The week strip is a rolling seven days, the freeze pill sits under it (M10 review L1)
The mockup shows Monday to Sunday and the freeze pill beside the title. The strip shows the last seven couple days ending today because that is what `streak_state()` returns, and it never has empty future cells; the pill sits under the strip so the title keeps its width in German on the S7 Edge. Both deviations are deliberate.

### D-125: Reconnect fetches the streak once (M10 review M3)
`SyncAction.catchUp(coupleId)` defaults to `refresh`. The questions, rating and appreciation actions fetch only their own data on a reconnect, `StreakSyncAction.catchUp` fetches the streak, and `StreakMilestoneSyncAction.catchUp` does nothing (no arrival is counted; Home asks the feed for a milestone it has not played). `StreakRepository.refresh()` runs one fetch at a time; a call that arrives meanwhile asks the running one to fetch once more. `takeMilestoneCelebration()` is behind its own mutex.

### D-126: The streak starts when the migration is deployed (M10 review L6)
No backfill of earlier answers and ratings: a streak of a couple that used the app before M10 starts from the day the migration reaches their database. The phone test script says so.

### D-127: Picked photos are copied into app storage before the upload (M11)
The Photo Picker URIs are only valid while the app holds the grant, so `MemoryUploads.stageAndEnqueue` copies each picked photo into the app's storage before it queues the work. The upload then works from the copy, even after the app has been closed. The staged copy is removed when its upload finishes.

### D-128: Memory photos upload to `{couple}/memories/{memory}/{uuid}.webp` without upsert (M11)
One object per photo, named by a fresh UUID, so a retry after a lost response cannot overwrite a photo that was already stored (`upsert = false`). `add_memory_photo` accepts only paths that start with the memory's own folder, so a photo can only be attached to the memory it was uploaded for.

### D-129: Uploads are expedited work with a progress notification (M11)
`MemoryPhotoUploadWorker` runs as expedited work with `RUN_AS_NON_EXPEDITED_WORK_REQUEST` as the fallback, so a quota limit delays it instead of failing it. It shows a low-importance progress notification through `setForeground` (data-sync type on Android 10 and later). Retries use exponential backoff from 30 seconds, so the upload resumes after a network drop without the app open. The phone test (airplane mode) is the check for this; the emulator cannot show it.

### D-130: Deleting a memory removes its files through a cleanup worker (M11)
`delete_memory` removes the rows and returns the storage paths, since SQL cannot delete storage objects. The app deletes those files and, if the network is down, `CleanupMemoryFilesWorker` retries with backoff. The milestone allowed either this or a daily job; the worker runs at once and needs no server job.

### D-131: A memory's changes from the partner reach the phone through the feed, and the list refreshes on open (M11)
The partner's creates, sides and photos emit feed events, which sync to the phone. A deletion has no event, so the Memories tab refreshes when it opens, unless it was refreshed in the last five seconds (`refreshUnlessFresh`).

### D-132: The feed shows one row per memory event; photo rows are not collapsed (M11)
`memory_photo_added` gets its own row, named by the memory's title. Collapsing several photo rows into one (the design's note) needs a grouping rule in the feed, which is not in this milestone. Memory rows show no 48 dp thumbnail yet: the feed would need a signed URL for each row.

### D-133: The Test partner adds a memory with a generated photo (M11)
`add_memory` creates the memory as the bot, so the bot is its creator and may attach the photo. The phone generates a small gradient photo (WebP, the same encoder as memory photos), uploads it into the memory's folder as the partner, then calls `add_memory_photo`. No image is bundled. `react_memory` writes the bot's side on every memory it has not answered yet. Both are in the pgTAP file `080_memories`.

### D-134: The mockup's extras are left out of M11 (M11)
Left out: the "Trip" tag pill, memory reactions, the share button, and the Places view (M19). Reactions and sharing need their own events and rules.

### D-135: The memory date defaults to the phone's date (M11)
The editor starts on today's date from the phone's clock. The couple's timezone is not used yet, so a memory made just after midnight can start on the previous day in the couple's own calendar. The date can always be changed.

### D-136: The add button is the design system's big button in a rounded square (M11)
The mockup's 58 dp gradient square is the existing 56 dp `BigLoveButton` with the plus icon and the `xl` radius, not a new component. It sits above the tab bar (its height and offset, plus the `s4` spacing) and at the screen's end inset.

### D-137: Memory cards use the `xl` radius (20 dp), not the mockup's 22 dp (M11)
The design system has one card radius for every card; the 2 dp difference is not worth a second radius.

### D-138: The Reveal "Save as memory" action is a neutral button (M11)
The mockup's chip is a button, not a filter tab, so it uses `FloveButtonVariant.Tonal` and the small size, not `FloveChip` (which announces itself as a tab). It sits under the thread, before the message field, and opens the editor with the question as the title. The mockup's "Plan it" chip is not in M11: it needs the event editor (M13).

### D-139: Memory pushes have Settings switches and go to the partner channel (M11)
`memory_created` and `memory_side_added` join the switchable push types, so they can be muted like the others. They use the partner channel. The German texts keep "Gegenüber" as the other partner texts do.

### D-140: Screenshots do not show photos (M11, test environment)
The screenshot tests load the stand-in photos (`android.resource`), but under Robolectric Coil paints none of them, so every photo tile in the screenshot files is empty. The layout around the photos is checked in the screenshots; the photos themselves are checked on the phone. Recorded in the PR for Burak's phone test.

### D-141: The memories empty state uses the design system's image placeholder until the art is made (M11)
The mockup's polaroid art is not in `art/README.md` yet, so the empty state shows the existing dashed placeholder. The art entry should be added with the next art pass.

### D-142: The editor and the full-screen viewer have screenshot tests (M11)
The editor is split into `MemoryEditorContent` (state and callbacks only) and a route that wires the view model, so the screenshots need no view model. Its scroll state is shared with the top bar, so the bar gets its background once the photo grid scrolls under it (the design's scrolled state).

### D-143: Photo uploads run as a data-sync foreground service (M11 review H1)
The upload work is expedited, and WorkManager's foreground notification needs the `dataSync` service type on Android 14 and up. The manifest merges `SystemForegroundService` with `foregroundServiceType="dataSync"` and declares `FOREGROUND_SERVICE_DATA_SYNC`. A failing `setForeground` is logged and ignored: the upload goes on without a notification instead of being cancelled. The worker logic is the plain function `runUploadWork`, tested without `work-testing`.

### D-144: The editor's day is the couple's day (M11 review H2, corrects D-135)
D-135 was wrong between midnight and the couple's day start: the phone's date is a day later than the server's. A new memory starts on the couple's today (`CoupleRepository.coupleToday`), the picker allows nothing after it, and a date nobody changed is sent as null so the server decides. A rejected `happened_on` shows its own message.

### D-145: The viewer handles its own gestures (M11 review H3)
`detectTransformGestures` took every drag, so the pager never saw a swipe. The viewer's loop consumes a gesture only with two fingers or while zoomed. Pan is clamped to the zoomed photo, and a double tap toggles 2.5x.

### D-146: One feed row per photo batch (M11 review M6)
`memory_photo_added` is written only when the same person has no `memory_created` or `memory_photo_added` event for that memory in the last 30 minutes. Photo positions are max+1 (L2).

### D-147: Asking for a memory side has its own event and push (M11 review M2)
`ask_memory_side(memory)` writes `memory_side_asked`, at most once per 12 hours per memory. It is Needs-you until the asked person writes their side, with its own push text and Settings switch. The generic nudge is no longer used for it.

### D-148: Photos have a 480 px small file (M11 review M5)
Each photo is encoded twice: 2048 px (q80) and 480 px (q75, `{uuid}_s.webp`). Both are uploaded before the full path is registered, the small path is derived from it, lists and grids sign the small one, the cover and the viewer the full one. Deleting a photo or a memory deletes both. Photos that exist only as full files (the dev partner's, older ones) show nothing until a refresh; new photos always have both.

### D-149: `list_memories` returns at most 500 and the feed knows it (M11 review M4, L9)
The list is capped at 500, newest first. The feed treats the list as complete only below the cap (`FeedContext.memoriesComplete`), so rows of older memories are not hidden. `refresh()` coalesces overlapping calls (a burst of five events costs at most two fetches), Home only refreshes On this day, and a refresh that finishes after sign-out writes nothing.

### D-150: Storage rules for memory photos (M11 review L1)
Inside `{couple}/memories/{memory}`, only the memory's creator (or a tester account, so the Test partner can upload) may insert objects, and only the uploader may update them. Other couple paths keep the old rules.

### D-151: No way to remove my own side (M11 review L7)
A side is part of the story both of you wrote; there is no remove function. Editing it is allowed. Revisit if Burak wants one.

### D-152: Upload recovery (M11 review M1, M8)
Staged photos survive failed work: at app start every folder with staged photos whose memory is known is queued again (the list is fetched once if a memory is missing), a stalled upload offers "Try again" on the memory, and the encoder returns null instead of crashing on a huge or damaged photo. Sign-out cancels the work and deletes the staged files; cleanup work is tagged so it can be cancelled.

### D-153: A missing small photo falls back to the full photo (M11 phone test)
Photos that were uploaded without a `_s.webp` file (before small files existed, or by older Test partner actions) showed nothing in the timeline, the grid and the thumbnails over the detail cover, because signing the missing small object fails. `SignedUrls.memoryPhoto` now answers a small path whose object is missing with the signed URL of the full photo. The lists then load the full image for those photos only; new photos always have both files.

### D-154: A `trigger_kind` column next to the occasion (M12)
Letters have three ways to open: a date (`date`, `anniversary`), a mood the receiver shares (`feel_sad`, `miss_me`, `cant_sleep`) and at once (`anytime`). The occasion says what the letter is for; `trigger_kind` says how it opens, so the server and the clients do not have to derive the rule from the occasion name. Check constraints on both columns (migration 20261231110000).

### D-155: Letter photos live in `couple-media` under the letter's own folder (M12)
`letter_bodies.photo_path` points to `{couple}/letters/{uuid}.webp` in the shared bucket, and storage rules allow a read of that object only when the letter's body is readable for the user (`private.can_read_letter_object`). The memories rules stay as they are; the carve-out is a separate branch.

### D-156: Mood triggers and occasion keys (M12)
A mood letter lists its trigger moods in `trigger_moods` (text array, for example `sad`), so a letter can wait on more than one feeling later without a schema change. Occasions are stored as the keys in the design (`feel_sad`, `miss_me`, ...) and the clients show the translated labels from `values/` and `values-de/`.

### D-157: The free limit counts letters your partner has not opened yet (M12, changed 2026-12-21)
Burak decided on 2026-12-21: a free sender may have at most three letters that the partner has not opened yet, **"any time" letters included** (`FLOVE:LIMIT_REACHED:sealed_letters`). A letter counts from the moment it is sealed (`sealed`) and while it is delivered but not opened (`delivered`); a slot is free again when the partner opens the letter. The count is per sender and per couple (an earlier couple's letters do not count, review L10), and `seal_letter` checks it before anything else, so an "any time" letter is refused as well. Premium has no limit. Withdrawing a sealed letter is not decided; it is added only if Burak asks. The first version counted only waiting letters and let "any time" letters through, which made the limit easy to get around.

### D-158: Mood letters are delivered by a trigger on `moods` (M12)
When a feeling is shared, `private.deliver_mood_letter()` delivers the oldest sealed mood letter from that sender that waits on this mood. One feeling delivers one letter, so a burst of shares does not open a pile of letters at once. Date letters are delivered by the 5-minute `deliver-letters` job.

### D-159: Who the delivery is attributed to, and silent delivery (M12)
`letter_delivered` is emitted with the sender as the actor, because the receiver is the one who is notified. An `anytime` letter writes only `letter_delivered`, never `letter_sealed`. A letter the receiver opened before the job ran is delivered silently: no push, and no "Needs you" row.

### D-160: An anniversary is a date letter (M12)
`anniversary` has `trigger_kind = date` and needs a date, like `date`. It is a separate occasion only for the label and the preset in the sheet.

### D-161: Letter list cached in Room, bodies never (M12)
Room holds the list of letters (metadata only, for the list and the countdowns, schema 9). The text and photo of a letter are fetched when it is opened and kept in memory only, so a sealed text never sits in the database on the device.

### D-162: Photos are uploaded in the foreground from the Writer (M12)
Unlike memories, a letter photo is not a WorkManager job: the Writer waits for the upload before it seals. If the upload fails, the Writer shows an error and the letter is not sealed. The price is that a photo uploaded before a failed seal stays in storage as an orphan; the cleanup of such files is not built yet.

### D-163: The Us tile counts letters to me (M12)
The Letters tile shows how many letters to me are ready to open, else how many are still sealed, else "Write one". Drafts and letters I sent do not count.

### D-164: Feed and push rows carry no letter text (M12)
The feed row and the push text say that a letter was sealed, delivered or opened; the letter text and title are not in the push payload or the feed, so a notification on a locked screen shows nothing of the letter.

### D-165: The Test partner can send a letter (M12)
`send_letter` in the do-everything count and the pending list (migration 20261231110100, dev action), and the Test partner button is enabled (`ready = true`). The action writes a letter from the partner and seals it: the occasion defaults to `cant_sleep` (it waits for my feeling); a date or anniversary letter opens 10 minutes later unless `minutes` says otherwise.

### D-166: Database tests ran locally in a stand-in harness (M12)
Docker is not available in this sandbox, so `supabase db reset` and `supabase test db` could not run here. The migrations and all pgTAP files from 000 to 090 were run against a local Postgres 16 with pgTAP and a shim for the Supabase schema (`auth`, `storage`, `extensions`, `vault`). The full suite was green there; CI runs the real `supabase test db`.

### D-167: Components moved to the design system (M12)
`ThreadBubble` (was private in the reveal screen), `FloveTimeSheet` (was private in notification settings), `LetterEnvelope` (new), `IconTile(size)` (a tile that is not large or small), `FloveTextField(singleLine)` (titles wrap) and `FloveTypography.reading` for the letter body. The sheets of the letters feature are split into a sheet and its content, so the screenshots can show them.

### D-168: The ready letter glows from its card, not from a shadow (M12)
The mockup glows the ready letter through its warm radial background and peach border, with no shadow. `floveGlow` on the card drew a hard rectangle behind it in the screenshots, so the card uses the `Warm` variant only.

### D-169: The sealed chip is an icon when the German text would wrap (M12)
The countdown row shows "313 T" and "8 Std" as text, and the sealed state as the lock icon alone in German, where "Verschlossen" wrapped onto two lines. The icon has the label as its content description.

### D-170: Drafts could not be deleted (M12, replaced by D-175)
The first version had no delete function for drafts. Review M12 M8 found that a free sender's slots could then be blocked for good. See D-175.

### D-171: Going to the background keeps the session and the route (M12 review C1)
supabase-kt sets the session status to `Initializing` when the app stops and reloads it when it starts again. The app mapped that to `SessionState.Unknown`, the route to `Loading`, and so `MainTabs` left the composition: every back stack and view model was lost and forms lost their text (also while the photo picker, another app, was open). Now `SessionRepository` keeps the last known state and lets only the first, cold-start `Unknown` through; `AppStartViewModel` keeps `Main` when the route would drop to `Loading`; `runCatchingFlove` waits (at most 5 s) until the status is no longer `Initializing`, so a request never goes out without the sign-in; a request that fails as unauthenticated never clears cached data. `docs/design/01-architecture.md` §5 says so in one line.

### D-172: How the sender sees a delivered or opened letter (M12 review H4, M4)
Card states are seen from the viewer (`Letter.cardState(me)`): the receiver's delivered letter is "Ready to open", the sender's is "Delivered, not opened yet" (no glow, no Open button), and an opened one reads "Opened <date>" for the sender. The letter view has a sender branch: it shows the sender's own text and photo (the sender may read `letter_bodies` at any time) and the thread once the partner has the letter, and never calls `open_letter`. A waiting date letter reads "To <partner> · opens <date>" for the sender and "From <partner> · opens <date>" for the receiver. A date letter whose time has come is shown as ready to the receiver before the job has delivered it; the server delivers it when it is opened (L1).

### D-173: Removing a draft's photo clears it on the server (M12 review M1, M7, L11)
`update_letter_draft` got `p_clear_photo`; a null `p_photo_path` still means "keep the photo". A new photo path must be an object the caller uploaded and no other letter uses (`FLOVE:INVALID:photo`). The app deletes the object of a photo that was replaced or removed through the Storage API (the uploader may delete); Supabase blocks DELETE on `storage.objects` from SQL, so the SQL functions cannot. Objects of a failed upload that no letter points to stay until the cleanup of M21.

### D-174: Back in the Writer asks before it throws text away (M12 review M3)
Back (and the system Back) with something typed shows "Keep this letter?" with "Save as draft" and "Discard"; tapping outside keeps writing. Saving needs a title and a text (the server requires both); without them only "Discard" is offered. A date letter saved as a draft without a valid future time gets tomorrow at 20:00, which the Writer shows when the draft is opened again. Nothing typed leaves at once. The form (title, text, date, time, photo) lives in `SavedStateHandle`; the picked photo is kept as a file in app storage and the path is saved, because the picker's access ends with the process.

### D-175: Drafts can be deleted (M12 review M8, replaces D-170)
`delete_letter_draft(p_letter)`: the sender only, drafts only (`FLOVE:CONFLICT` otherwise); it deletes the row and the body and returns the photo path, which the app deletes through the Storage API. The Writer has "Delete draft" (with a confirmation), and a draft card in "From you" has a delete button with the same confirmation. A free sender can no longer lose slots to drafts they cannot remove.

### D-176: Forms that keep their input when the app is stopped (M12 review C1)
`SavedStateHandle` now holds: the letter Writer (title, text, date, time, photo file), the memory editor (title, place, my side, day, picked photos copied to app storage), Tonight (rating and line), the Reveal reply and the letter thread reply. Already kept before: the answer field (`rememberSaveable`), the appreciation sheet, the memory side draft, onboarding and pairing. **Not kept:** the sign-in, sign-up and password screens. A password must never go into a saved state, and the e-mail is one field that the person types again in a few seconds; these screens only exist before the first sign-in, where the app is not in the background for long.

### D-177: A delivered letter row is Needs you only for a letter the phone has (M12 review M6)
`FeedContext.deliveredLetterIds` is the set of letters Room has as delivered to me and not opened. A `letter_delivered` row is Needs you only while its letter is in it. Before the letter list has loaded, nothing is, so old delivered rows no longer count as Needs you on a fresh start; a letter I wrote never is.

### D-178: Automatic events are made by triggers, not by accept_invite (M13)
Birthdays and the anniversary are rows of `events` with `auto = true` and an `auto_key` that is unique per couple. Triggers on `couple_members` (insert), `couples.together_since` and `profiles.birthday` call `private.sync_auto_events`. `accept_invite` stays as it is: the triggers cover every way a couple forms, not only the invite. Birthdays repeat yearly with `who = both`, the anniversary yearly from `together_since`; neither counts as "together" by default. `set_birthday` accepts 1900 to tomorrow (`FLOVE:INVALID:birthday`).

### D-179: Recurrence is expanded in SQL in the couple's time zone (M13)
`private.event_occurrences` keeps the local time of day in the couple's time zone, so a 20:00 event stays at 20:00 across the daylight saving change in Berlin (the UTC time moves) and an Istanbul event keeps its UTC time all year. Monthly events on the 29th to 31st fall on the last day of shorter months, and a 29 February yearly event falls on 28 February in other years. Only weekly, monthly and yearly exist (the milestone's "out of scope"). `events_between` takes at most 800 days (`FLOVE:INVALID:range`).

### D-180: A reminder fires once, in a five-minute window after its time (M13)
The `event-reminders` job runs every five minutes. An occurrence is due for an offset when `start - offset <= now < start + 5 min`, and `event_reminders_sent` (event, occurrence, minutes) makes it fire once however often the job runs. The milestone asks for "the next 10 minutes"; a window that starts at the reminder time and ends five minutes after it catches every reminder even when the job runs late, and nothing is sent after the event has started. The offsets are fixed to the editor's choices: at the time, 10 minutes, 30 minutes, 1 hour, 2 hours, 1 day.

### D-181: Event pushes go to the attendees (M13)
`enqueue_push` pushes `event_created` and `event_updated` only to the people the event is for: "me" is the creator alone, so a "me" event is not pushed to the partner. The partner still sees it in the calendar and in the feed (the couple's feed is shared). Reminders go to the attendees too.

### D-182: A silent `event_changed` row tells the partner's app to refetch (M13)
Deleting an event, hiding an automatic event and a changed birthday or anniversary add a feed row of type `event_changed` with `silent = true`. It is not in `push_types`, so it produces no push, and the app reads it as a refresh signal and does not show it in the feed. No new calendar data travels in it.

### D-183: Hiding is for automatic events only, and it is for the couple (M13)
Only an automatic event can be hidden (`set_event_hidden`); the flag is on the row, so both partners see the same calendar. A re-sync keeps a hidden event hidden. M13 has no screen to bring a hidden event back; that is a known limit, to be settled with the birthday editing of M16.

### D-184: Needs you for an event (M13)
An event row is Needs you for me when I am an attendee, I have not answered, and the event starts no more than a day ago. An event I created for "me" alone is never Needs you. Answers (`event_response`) are never Needs you. The rule runs on the phone against `event_list()`, like the letter rule of D-177.

### D-185: The Test partner plans, sets birthdays and answers events (M13)
`plan_event` (title, minutes, "We'll be together" on, reminder 10 minutes), `set_birthday` (14 March 1994 by default) and `respond_events` (yes to each event the bot is asked to attend and has not answered; never its own events). `respond_events` is pending only while such an event exists, so the exact pending list of the M04A test (050) does not change; the other two are buttons only.

### D-186: An update sends every field (M13)
`update_event` replaces all fields (title, notes, start, end, all day, kind, together, recurrence, who, reminders). A field that is left out is reset to its default, so the app always sends the whole form.

### D-187: The calendar shows the chosen day's events under the month, not the mockup's "Coming up" list (M13)
The mockup's "Coming up" list is replaced by a day list: the selected day starts as today, and tapping a day in the grid shows its events under it. The grid already marks the days with events, and one list shape serves every day. If Burak wants the mockup's list, it can be added in a later milestone; this is for him to confirm in the PR.

### D-188: The Home card counts down with 30-second ticks (M13)
`NextTogetherViewModel` emits the clock every 30 seconds and stops five seconds after the last subscriber. The card calls `calendar.refresh()` on init, so the server's answer and the Needs you rule are current when Home opens.

### D-189: The countdown reads "Today!", and Home uses short units (M13)
On the day itself the countdown says "Today!" on both the calendar card and Home. The calendar card shows the number with the full unit word under it ("3 days", German "3 Tage"); Home uses the short forms "15 min", "3 h", "2 d" (German "15 Min.", "3 Std.", "3 T").

### D-190: The week starts on the locale's first day, with a region fallback (M13)
The month grid starts on the first day of the week for the locale's region: Sunday for en-US, Monday for de-DE. A language without a region (for example "de") uses its usual region, because the JVM's `WeekFields` returned Sunday for plain German.

### D-191: Editor defaults (M13)
A new event is kind Plan, for both of us, starts at the next full hour in the couple's time zone, and has no end. Turning "All day" on clears the end and keeps the date; turning it off sets 19:00. Moving the start keeps the duration. "Make it a date" opens the editor with kind Date night and "We'll be together" on.

### D-192: Reveal and Us entry points (M13)
Reveal gets "Make it a date" beside "Save as memory". The Us tile "Calendar" sits in the second row, before Settings.

### D-193: The Home card shows its label, countdown and title on separate lines (M13)
At 360 dp the single line "Nächstes Wiedersehen: 15 Min." was cut off in German. `home_next_together` is now the label alone ("Next together", "Nächstes Wiedersehen"), the countdown is the heading and the event title sits below. The label uses the eyebrow style in the calendar colour, as the calendar card does.

### D-194: The calendar's time column is 64 dp (M13)
The time of an event ("7:00 PM") was cut to "7:00 P…" in 50 dp. `FloveSizes.calendarWhen` is 64 dp on both reference phones.

### D-195: Event rows in the feed open the event (M13)
An event that was created or changed opens the event detail from the feed, and the row's action reads "Respond" when the user is asked to answer. The response rows open the same detail.

### D-196: The detail shows the occurrence that was tapped (M13 review H1, 2026-12-21)
Decision: the calendar, the reminder link (`flove://open/event/<id>/<yyyy-mm-dd>`) and the feed open the detail with a day. The app computes that occurrence's times from the event's recurrence in the couple's zone. A day the event does not fall on, or no day, falls back to the next occurrence from today (`get_event` returns it), then to the first one. Repeating events also say since when.
Why: a birthday showed the birth year's date and weekday.

### D-197: The next "together" card moves on by itself (M13 review H2, 2026-12-21; updates D-188)
Decision: `next_together()` keeps a running event until its end (two hours after the start without one). The app hides an ended event at once and reads the next one once. It also reads when the app comes to the front (at most once a minute) and when Home or the calendar opens.
Why: the card said "Today!" until something else refreshed the calendar.
Instead of: a scheduled refresh at the start time, or realtime.

### D-198: All-day reminders are sent at 9:00 (M13 review M1, L7, 2026-12-21; updates D-180)
Decision: an all-day event offers "On the day (9:00)" (`-540`) and "The day before (9:00)" (`900`), counted back from local midnight and due for three hours. Old all-day offsets were converted. A reminder whose time had passed when the event was scheduled (`events.armed_at`) is never sent, and the title says how far ahead it is.
Why: every offset counted from 00:00, so reminders arrived in the night.

### D-199: Moving an event re-arms reminders and asks again (M13 review M3, 2026-12-21)
Decision: a new start, all-day flag, recurrence or reminder list re-arms the reminders. A new start, all-day flag or recurrence also removes the partner's answer, and the push says the time changed. The push's dedupe key holds the start.
Why: a moved dinner never reminded again and kept a "Yes" to the old time.

### D-200: The event editor keeps its input and asks before discarding (M13 review M4, 2026-12-21)
Decision: the form is in `SavedStateHandle` (the editor joins D-176's list). Back with changes opens "Discard this event?".

### D-201: A changed couple time zone keeps the dates (M13 review M8, 2026-12-21)
Decision: a trigger on `couples.timezone` moves all-day events to the same local date in the new zone and syncs birthdays and the anniversary again. Timed events keep their instant.

### D-202: "Coming up" under the day list (Burak, 2026-12-22; replaces D-187)
Decision: while today is selected, the next three events after today (within 90 days) are listed under the day list, with their date in the time column. Nothing upcoming leaves the section out.

### D-203: Birthdays and the anniversary remind both of us (Burak, 2026-12-22; updates D-178)
Decision: automatic events get "The day before (9:00)" on insert and once on the existing rows. A re-sync keeps what the row has. The `event_reminder` notification switch turns it off.

### D-204: "We'll be together" means both of us (Burak, 2026-12-22; updates D-191)
Decision: with the switch on, the event is for both and "Who's in it" is hidden. Off, it is "Just me" or "Just <partner>". A new event starts with the switch on. The server refuses any other combination for events a person makes. So there is no longer a "both, but not together" event.
Why: an event for one person could be the couple's next time together.

### D-205: Smaller choices of the M13 review fixes (2026-12-21)
Decision:
- `next_together` skips an event either partner said No to (L4).
- "Repeats" is four chips in two columns, not a segmented control, which cut off "Wöchentlich" and "Monatlich" on a 360 dp phone.
- The calendar's cards no longer pad their content twice, so the day list starts on screen on a small phone (L9).
- On the answers screen "Make it a date" wraps to its own line when both buttons don't fit (L14).
- The zone note keeps the zone id ("Europe/Berlin").
- The Home card still opens the calendar, not the event.

### D-206: "Just me" events reach the partner (Burak, 2026-12-22; updates D-181)
Decision: a new "Just me" event pushes the partner once ("Deniz added Dentist to the calendar") and reads in their feed as the other one's own plan, with Open. No Respond, no Needs you, no reminders for them. A change to it is a feed row only: a push for every edit of someone else's errand would be noise.

### D-207: A reminder in quiet hours is shown quietly, not dropped (2026-12-22)
Decision: the outbox has `quiet` beside `silent`. Event reminders in quiet hours are `quiet` and shown on a low-importance channel. Other push types keep today's behaviour (silent).
Why: a reminder has no feed row, so a silent one was lost. This is the likely cause of the missing 2-hour reminder in Burak's phone test; flove-dev could not be queried to confirm it.

### D-208: Home "Coming up" (Burak, 2026-12-22; updates D-188)
Decision: it replaces the "Next together" card. A main card (next time together), a warm card for each birthday and the anniversary within 92 days, then three events a person made. "Together" includes meeting remotely (D-204), so German says "Nächstes Mal zusammen", not "Wiedersehen".
Smaller choices: the three rows leave out birthdays and the anniversary, so those never take a slot or show twice; the repository reads 400 days ahead so the three rows fill in a quiet calendar; countdown texts stay as they were.

### D-209: An event without an end is past once it starts (Burak, 2026-12-22; updates D-197)
Decision: without an end, a timed event leaves Home and "next time together" at its start, not two hours later. In the calendar, past events (ended, or started without an end; all-day ones from the next day) read dimmed.

### D-210: Faster checks: affected modules for steps, full run on the final push (Burak, 2026-12-22; updates D-83)
Decision: `ciCheck` is split into `ciLint` (formatting, detekt, design tokens, Flove B check, Android lint) and `ciTest` (unit and screenshot tests). CI runs them, and the APK build, as three jobs at the same time instead of one after the other. New tasks `affectedLint`, `affectedTest` and `affectedCheck` check only the modules a branch changed and every module that uses them (rules in `docs/design/11-ci-cd.md` §2). Claude Code runs `affectedCheck` before each step push; CI runs the affected tasks for PRs with the `tests-only` label. The final push (label removed) and master run the full `ciCheck`. PR runs now save their Gradle cache, so the next push of the same PR restores every compile, lint and test task whose inputs did not change.
Why: checks were the slowest part of a milestone (7.5 to 11 minutes of checks, then 4.5 to 6.5 minutes of APK build, in one job), and every push of a PR recompiled everything that differed from master because PR runs only read the cache. The full run before review keeps the same safety net.

### D-211: Answer options carry an icon (M14)
Decision: an option in the game YAML may name an `icon` from `content/games/option-icons.txt`; the script checks it, and the app shows a sparkle when there is none. The icon is part of the prompt revision.
Why: the answer tiles, the reveal and the results read faster with a picture, and guessing one from the text in the app would be wrong half the time.

### D-212: A card opens only when both have completed it (M14; stricter than 02-backend.md §4.10)
Decision: in live rounds and Deep Talk, a card opens when both partners have answered or passed it in every role, not "in the same role".
Why: in Know Me, seeing the partner's own answer after answering for myself would give away the guess I still have to make.

### D-213: Quiet game events (M14)
Decision: answers, reactions and ended rounds send a silent `game_changed` so the other phone refreshes. `game_reaction` writes at most one feed row per round and person in 30 minutes (review M14 L6: per person on purpose, so a partner's reaction is never silenced by mine).
Why: a reveal has up to 12 cards and a reaction on each would flood the feed.

### D-214: Games are stored on the phone as whole documents, answers in a queue (M14)
Decision: Room holds Explore and each round as the JSON the server returned, plus a queue of answers. An answer shows at once and is sent in order; without internet it waits. After five server errors, or when the server refuses it, it is dropped and the round is fetched again.
Why: a round is always read and shown as a whole, so tables per card would only add mapping code.

### D-215: When the intro shows (M14)
Decision: the intro (how it plays, own time or together) shows for the first round of a type and always from the type page. Later starts from Explore's cards open the round directly.
Why: the steps help once; after that they are one tap too many.

### D-216: How live play behaves (M14)
Decision: "Together now" turns an open round into a live one only if nobody has answered yet. The 5-second ring runs only while both are in the round. A live turn finishes by itself after the last card. The phone that opens a card sends the signal and waits 0.4 s, so both cards turn together.
Why: nobody should lose a pick to a timer while playing alone, and "Finish" has no meaning once every card was opened together.

### D-217: Where the screens differ from the mockups (M14; Burak allowed improvements)
Decision: "Pick for tonight" shows two decks side by side instead of one. Reveal and waiting are centred on tall phones. The results page has a coloured heading with a count per section, in-sync bars split into one segment per guess, and every card of the round to open. The "Discuss" button is left out: each card has "Tell me more". There are four reactions.
Why: the same information reads faster, and a general "Discuss" had no card to belong to.

### D-218: Taking a prompt to a call (M14)
Decision: "Plan a call" after Deep Talk opens the calendar editor as a Plan, with the question as its title. Nothing is created until it is saved.

### D-219: A reveal counts as seen once the finished round was on screen (M14)
Decision: leaving halfway through the reveal is fine; opening the round again goes to its results, where every card can be opened.
Why: "needs you" in the feed must not stay because someone skipped to the results.

### D-220: Shared game words live in `core/ui` (M14)
Decision: names of types, areas and depths, the comfort sheet and the premium sheet are in `core/ui`, used by `feature/explore` and `feature/games`. A round is its own module.
Why: features must not depend on each other, and both need the same words in two languages.

### D-221: The love map is a flower, not a radar (M15; Burak allowed improvements)
Decision: each of the 13 areas is a petal: its length is how much we explored, a line inside it how often our guesses landed. A tap on a petal tells its numbers. A petal is full at 8 different cards answered by both, and wish and rating cards count too.
Why: on a radar the shape depends on the order of the areas and 13 labels don't fit a small phone. A share of all prompts would make the map shrink with every new deck.

### D-222: What a check-up stores and shows (M15)
Decision: `focus_area` holds the prompt's key; the server adds its title. The wishes stay in `game_growth` and are not copied into `game_results`. Finishing without an area and a wish is refused (`FLOVE:INVALID:growth`). A check-up asks about every area of the deck, so it does not use the comfort level. A wish cannot be deleted afterwards; a rating can.
Why: the key stays the same when a text is edited, and one place for the wishes means one privacy rule.

### D-223: The free check-up of the month (M15)
Decision: it counts from the day the round was started, by calendar month in the couple's time zone. A check-up that was ended before both finished gives the month back. The month turns at midnight in the couple's zone: the day start (03:00) does not move it (review M15 M5). The deck card shows "Next check-up from …" and leads to the premium sheet.

### D-224: The one-week experiment (M15)
Decision: seven days with the first day counted. "Not yet" keeps it going and can still become a yes; once the week is over the choice is "Yes, we did" or "No" (review M15 L15). The phone counts today itself, so the week moves on offline and past the day start (L1). An older check-up offers no new experiment while a later one's is running (L4). It stays on What we've learned for 14 days after its end. "Change it" offers both wishes again; the old experiment becomes `changed`. Either of us answers for both.

### D-225: Wishes and ratings are never shown card by card (M15)
Decision: Wish List and the check-up have one shared page instead of a card-by-card reveal, and the results list only shared wishes or strengths, plus my own answers under "Only you see these". Nothing says how many were not shared, and there are no reactions or threads on cards that are not shared. The server refuses both too (`FLOVE:NOT_FOUND`): always on rating cards, on wish cards unless both said yes (review M15 M1). Taking my own reaction back stays possible.
Why: a skipped or empty card would tell what the partner said.

### D-226: Same Page and the talk decks lie open (M15)
Decision: their cards are not flipped; both dots land on the line and then the verdict and hearts follow. A gap of one step still counts as aligned. The "Worth a chat" card carries "Talk about it" and "Plan a call", so the separate call card shows only when there is no gap.

### D-227: The Know Me chart adds up (M15)
Decision: "Know Me over time" shows all guesses in sync so far, round by round; each point tells that round's own result.
Why: the design says it always counts up. A line per round would go down after a bad evening.

### D-228: Shared wishes without a state until M16 (M15)
Decision: "Wishes you share" lists every shared yes with "Plan it". Planned, on the bucket list and done come with the bucket list in M16. The three unbuilt parts have no buttons yet: bucket list, repair guide and the weekly check-in question.

### D-229: The feed row of an experiment names the area only (M15)
Decision: `game_experiment_set` writes a feed row without a push. It says the area ("Time just for us"), never the wish.

### D-230: The Test partner in the new games (M15)
Decision: it answers every third slider far from mine, so a "Worth a chat" always appears; wishes in a fixed mix of yes, maybe and no; in a check-up it picks the first area and writes a wish; its pause word is "Pineapple".

### D-231: Home's hero and live presence (design polish)
Decision: the Home hero is a full page top, not a card, and may be taller than 34% of a small screen. Home joins the couple's live channel, so both see "Deniz is here" while the other has Flove open. Burak approved this.
Why: the live state was known only inside Explore and games. Being on Home is its own place (`home`) and is left out of `GamesLive.partner`, so Explore's "Play live" still appears only when the partner is in Explore or a round.
Note: a phone with an older build doesn't know `home` and shows its partner as "here now" in Explore until it is updated.

### D-232: One look for the whole app, drawn in code (design polish)
Decision: cards outside Explore use Explore's light (`FloveCard`), corners, entrance and count-up; the shared pieces moved from `games/` to the design system. The three old card images are deleted everywhere. Small pictures are drawn (`SceneArt`) in place of images and "IMG" boxes, so eight of the ten icons in `art/README.md` are no longer needed.
Why: one style, no files to wait for, and the pictures can move and react (the jar fills with the notes).

### D-233: A refused answer is said on the round (review M14 H1)
The server's refusals are kept in memory (`GamesRepository.refused`) until the round's screen has shown them. A card that opened meanwhile: "That card had opened already, so your first answer counts." A refused Finish with unanswered cards: "Some answers are missing." Anything else: "Couldn't save that answer." A refused Deep Talk text stays in the field and the screen does not move on; Next then opens the card. A server error holds only that round's queued rows; a missing connection still stops the queue.

### D-234: One action for thread messages (review M14 H2)
`thread_message` is bound to `ThreadSyncAction`, which refreshes the questions (and through them letters) and the games. The signal does not say which subject it belongs to, and games only refetches what is on screen.

### D-235: Pass on the guess passes the guess (review M14 M2)
"Pass skips both" holds on the first step. On the guess step, when my own answer about myself is in, only the guess is passed.

### D-236: Results without both partners are emptied (review M14 M4)
An `after delete` trigger on `game_answers` recomputes the results of finished rounds. A round with one player left compares nobody, so its numbers and lists are zeroed. Without this, This or That would compare the remaining person with themself.

### D-237: No counts on the Know Me result lists (review M14 L2)
The two rails stay; the count badges next to their headings are gone, because side by side they read as a score per person (rule 2). The mockup shows them.

### D-238: Smaller rules from the M14 review
The type intro is remembered per user on the phone (L4), so couples who already played see each intro once more. A nudge needs my own turn handed over (L5). Cached rounds that are not open, waiting or recent and were not written for 30 days are dropped; another couple's cache and queue are cleared (L7, Room 12). Older rounds on a free couple show a locked page (M1).

### D-239: Wish List and the check-up have their own waiting texts (review M15 H1)
Nothing is flipped in these two games, so their waiting page, ready page, partner pill and Explore card say that only what we share will show. They have no stack of sealed cards.
Why: "you flip them together" reads as if a "Not for me" or a low rating would be opened later.

### D-240: Smaller rules from the M15 review
Wish List has no Pass button (L5). History shows one Know Me chart, without the small curve in the story card (L6). Both faces on a pause word only when both wrote the same one (L14).

### D-241: One state call for the extras, one module for their screens (M16)
Decision: `extras_state()` feeds Explore, Us, the five screens and the wish buttons of the games. The check-in uses the rounds' page frame, which moved to `core:ui` with the thread sheet.
Why: one cache works offline and one refresh keeps every place in step.

### D-242: A check-in keeps a copy of its questions (M16)
Decision: `checkin_cards` copies the questions when the week's check-in starts. Threads and reactions belong to a card (subject type `checkin`, link `flove://open/checkin/{id}/{card}`).
Why: a content update in the middle of a week can't change what was asked.

### D-243: When the check-in asks about the experiment, and what the answers do (M16)
Decision: the question is there only if the experiment was running when the week's check-in was made (review M16 M1; before, until the first answer). The status changes once both finished: one Yes makes it "tried", otherwise "not tried"; "Let's change it" from both counts as not tried, and the reveal offers the other wish. "One more week" adds 7 days, works only from the newest check-in that asked, and keeps that it was tried before (review M16 L1, L2). After the week ends, a check-in can still be answered if the partner finished it less than 3 days ago (D-249).
Why: nobody gets a new question after finishing, and a late answer isn't lost.

### D-244: The partner's cup shows after mine (M16)
Decision: until I filled in mine, I only see that the partner did. A way with 0 hearts is never in a top three; the earlier way wins a tie. A cup belongs to the couple it was filled in with: after re-pairing both start with an empty one (review M16 M3).
Why: the same rule as the games: answer first, then see both.

### D-245: One bucket item per shared wish (M16)
Decision: an item from Wish List or date ideas takes its title from the server, which checks that both said yes. For a Same Page pick the server checks that the option is in both top threes and takes its words from the card (review M16 L3). Adding the same one again returns the same item. A wish with a calendar event of the same title counts as planned.
Why: both partners can tap the button without making two items, and nobody can use it to test for a hidden No.

### D-246: Date ideas come in one order for both (M16)
Decision: the order is fixed per couple, with ideas for apart earlier when the couple lives apart. 80 ideas are free, 40 are premium. Everything else in M16 is free.
Why: both see the same ideas in the same week, so matches happen.

### D-247: Read marks are sent one batch at a time (M16)
Decision: a lock around `FeedRepository.flushUnsynced`. Two syncs at once sent the same marks twice (harmless on the server, and it failed `openingARowMarksItReadAndTheServerIsTold` now and then).

### D-248: Fetching a round and sending answers take turns (M16)
Decision: `GamesRepository.refreshRound` fetches under the same lock as the answer queue. A copy fetched just before an answer went out could arrive after it and hide that answer until the next refresh.

### D-249: Last week's check-in stays while it can still be finished (review M16 H1)
Decision: when one of us finished and the week turns over, `extras_state()` returns it as `late_checkin` with `late_until` (3 days after that Finish). Explore and Needs you show it before this week's to the one who has not finished. The one who finished sees it waiting until this week's has begun. Finish after that says that the week is over and drops the draft; drafts of other weeks go at the next refresh (L7).
Why: one of us finishing on Sunday and the other on Monday is the usual case.

### D-250: "It's a match" shows on both phones (review M16 M4)
Decision: each phone remembers which matches it has shown. An unseen one takes the whole screen when Date ideas opens (also from the push) or arrives while it is open, one at a time. After the first, only the two newest others follow; the rest are in Matches. On a phone that never opened Date ideas, matches older than a day count as shown.
Why: after a partner's long evening of swiping, twenty full screens in a row would be a chore.

### D-251: The extras are fetched where something can have changed (review M16 M2)
Decision: a vote fetches the state only when it made a match, a round only on finished Wish List and Same Page rounds, and a message refetches only the check-in on the screen.

### D-252: The JVM modules compile against the Java 8 API (S7 crash on Us and Explore)
Decision: `core:model` and `core:common` compile their main code with `-Xjdk-release=1.8` (and Java 8 bytecode), so a JDK call that Android 8.0 lacks fails the build. `ExtrasState.monday`/`today`, `CheckIn.endsOn` and `Experiment.today` defaulted to `LocalDate.EPOCH` (Java 9). Android 8 has no such field, so Us and Explore, the only tabs that read the extras, crashed on the S7 with `NoSuchFieldError`. The defaults are now `LocalDate.ofEpochDay(0)`, the same day.
Why: Android lint's NewApi check, which catches such calls in the Android modules, never runs on plain Kotlin/JVM modules, and the unit tests run on JDK 21, which has the field. Robolectric at API 26 uses the JDK's own `java.time`, so it can't catch it either.

### D-253: Dev builds keep the last crash on the phone
Decision: `feature:devtools` (debug builds and the dev APKs, never the Play build) installs a crash handler that writes the stack trace, app version and phone model to the app's files, and opens it at the next start with Copy and Share. Closing it deletes it.
Why: Burak tests on his phone without a cable or Android tools, so logcat isn't available to him.

### D-254: A new day start counts from the next day (M17)
Decision: a changed day start or time zone waits in `couples.pending_*` until the running day would end under the old or the new rule. The app and the server use the same rule (`CoupleDay.today`, `private.couple_day_at`).
Why: changed at once, a day could come twice or be skipped, and the streak with it.

### D-255: Exports have their own private bucket (M17)
Decision: `exports/{user_id}/…` instead of the couple's folder in the design. No client can list or read it; the file comes through a signed link of 7 days, and a nightly job deletes files older than that.
Why: in the couple's folder the partner could read my export, with my own unshared answers in it.

### D-256: The server checks the second sign-in (M17)
Decision: `delete-account` reads the time of the last sign-in from the token (`amr`) and refuses after 10 minutes. With Google, the app compares the account of the ID token with its own before it signs in.
Why: a check only in the app protects nobody from a stolen session, and another Google account would switch the phone to that account.

### D-257: What deletion removes (M17)
Decision: my account, my files and what only I own go at once. The couple with its folder goes when nobody belongs to it any more, at the latest in the nightly purge.
An ended couple is kept, unreadable for both, while one of the two accounts still exists (Burak, 2026-12-23): there is no time limit after unpairing.

### D-258: The Test partner's "Unpair" is not part of "Do everything" (M17)
Why: it ends the couple, which nobody expects from that button.

### D-259: The licence list is made by our own Gradle task (M17)
Decision: `./gradlew :app:updateLicences` writes `licences.json` from the POMs of the release build; it is committed. `licencesCheck` runs with lint and fails when a library group is missing. Libraries are listed by group, not by artifact.
Why: no new dependency, and no Maven requests for POMs in every CI build.

### D-260: Settings open from Pairing too (M17)
Decision: the gear on the Pairing screen opens Settings without the couple's parts.
Why: after unpairing there are no tabs, and Google Play asks that an account can always be deleted in the app.

### D-261: The goodbye page belongs to the app, not to a screen (M17)
Decision: `Farewell` marks the deletion, and the page lies over everything until it is closed.
Why: the session ends with the account, which removes the screen that deleted it.

### D-262: All art is drawn in code (M19)
Decision: no generated images (Burak, 2026-12-23: vector graphics are good enough). The crown and one scene per question kind are new, and so are the map pins (`Scene.Pins`, review M19 L2): M20 only places them on the location consent screen and the empty Places list. `ImagePlaceholder` is deleted instead of guarded by a test: code that doesn't exist can't be used. `tools/art/convert.py` is not needed.

### D-263: One deck of cards for the daily questions (M19)
Decision: Home's card and the questions page show the same drawn hand of today's cards over a close, half see-through detail of the hero picture (Burak: it shouldn't look like the hero again). It replaces the progress bars. Options carry the letters A, B, C, and a revealed card opens its answers wherever it is tapped. What can be answered and when it opens is unchanged.
Why: Burak didn't like the old card and page and asked for this; the mockup `04-home.html` has a violet gradient there, not the hero picture.

### D-264: Loops rest when nobody can see them (M19)
Decision: the heartbeat and the loading skeleton stop with animations off and off screen (review item L26; the heartbeat since D-279). The unused `floaty` modifier is gone.
Why: an infinite transition asks for a frame every 16 ms even when its value doesn't change.

### D-265: Adaptive launcher icon with a themed layer (M19)
Decision: `mipmap-anydpi/ic_launcher.xml` uses the layers M00 made but never wired. Flove B gets its own violet background and the B badge inside the area every launcher shape shows; `partnerBVariantCheck` checks for it.

### D-266: One `MainDispatcherRule` that ends what a test leaves running (M19)
Decision: the 16 copies of the rule are one in `core:testing`. After each test it cancels everything that ran on Main and waits for it, then gives Main back.
Why: nobody clears the view models of a test. They called Main from database threads while the next test replaced it, and the runs on `master` after M16 and M17 failed in a different test each time ("Dispatchers.Main is used concurrently with setting it"). It implements the coroutines-internal `Delay`, so check it (its own test does) whenever `kotlinx-coroutines` is updated. It waits 5 seconds for a stuck job (review M19 L12).

### D-267: The cup sheet stays until its save is over (M19)
Decision: `CupUiState.rating` also holds while a save is running.
Why: the saved cup could show before the save had ended, and its end then closed a sheet opened again in that moment. This is what made `ExtrasViewModelsTest` time out now and then since M16; its limit is back to 30 s.

### D-268: The map is MapLibre with OpenFreeMap tiles, no Google Maps (M20)
Decision: M20's map uses MapLibre Native for Android (OpenGL ES build, `org.maplibre.gl:android-sdk-opengl`) with OpenFreeMap vector tiles and our own dark style made from OpenFreeMap's `dark` style. No Google Maps SDK, no Maps Compose, no `MAPS_API_KEY`; M20 removes the key wiring M00 added. Location stays on Play services (fused location, geofencing). No address search in M20; names for places may come from Android's `Geocoder`, never from the public Nominatim API. Attribution stays visible on every map.
Why: Burak (2026-12-23) wants location to cost nothing and need no billing account. Google Maps needs a Cloud billing account and a key; MapLibre and OpenFreeMap need neither, allow commercial use and run on Android 8. The OpenGL build is chosen because the default artifact is Vulkan-only and the S7 Edge's Vulkan drivers are old.

### D-269: How long a position lives (M20)
Decision: a live position expires 24 hours after it was told, a trip's with the trip. Pausing deletes it like switching off does. On the phone positions exist only in memory: the copy in Room has the consent and the places, never a position.
Why: §1 promises the latest spot only. Without an end, a phone that is switched off would show a week-old spot.

### D-270: What a yes survives (M20)
Decision: losing Premium keeps both answers and deletes the positions; unpairing deletes everything about location. "Not now" is a no at the server, so the question leaves the partner's "Needs you".

### D-271: Quiet about pauses, twelve hours between reminders (M20)
Decision: pausing and stopping never ring the partner's phone; the screens just update, and stopping has a feed row. "Remind" works every 12 hours. Starting a trip sends no push.
Why: a push "Deniz paused" would ask for the reason that §1 says nobody asks for.

### D-272: Places have a picture, a side and a switch (M20)
Decision: a place has an icon (home, work, uni, gym, café, pin), says whose arrivals it tells about, and can be switched off without deleting it. Both may edit every place. Arriving counts after two minutes inside, nothing is told when a place is made while standing in it, the same event twice is one, and events older than six hours are dropped.

### D-273: "Places" in Memories is free (M20)
Decision: memories on the map, and choosing where one happened, need no Premium. Burak can change this in the PR.
Why: it shares nobody's position; it is a place somebody picked, like the place name that was always free.

### D-274: `core:map` and `core:location` (M20)
Decision: the map is a module of its own that hides MapLibre behind `FloveMap`; what the phone does (position, trip service, geofences) is `core:location` behind interfaces. `feature:location` and `feature:memories` use both. Pins are drawn on a canvas in the design system's colours instead of capturing composables, and the credits are a line of text next to MapLibre's button. Tests put a drawn sketch in place of the map (`LocalMapSurface`).
Why: Memories needs the map without the consent screens. A captured composable is a hardware bitmap on Android 8, which MapLibre cannot read.

### D-275: No "By car" (M20)
Decision: the map's third number is when the spot was updated, not the mockup's driving time.
Why: driving times need a routing service, which costs money or sends both positions to somebody else.

### D-278: "Remove animations" is followed live (review M19 M3)
Decision: `MainActivity` provides `LocalAnimationsEnabled` from an `AnimationsSetting` (a `ContentObserver`, registered while the activity is started). `rememberAnimationsEnabled()` reads it and keeps the one-off read for previews and screenshot tests. `rememberLoop`, which every endless loop goes through, checks it itself and goes back to its resting picture. The games' pick timer keeps counting: it is a rule of the game, not an animation.
Why: Flove stays in memory on the S7, so a value read once per screen kept the pictures moving.

### D-279: The heartbeat is a loop that rests off screen (review M19 M2)
Decision: `BigLoveButton` and `HeroHeart` find out their own visibility and beat in `graphicsLayer` only; `pulse` means "allowed to move". This updates D-264.
Why: it kept running, and recomposing, on the part of Home below the fold.

### D-280: Reveal opens at the answers (review M19 M4)
Decision: the view model notes how many messages were there at the first successful load; the page scrolls to the end only for messages beyond that.
Why: with a conversation, the verdict and answers were scrolled away on a small phone.

### D-281: Still pictures when nothing moves (review M19 M1, L14)
Decision: the standing card of the deck breathes in a layer of its own, the lake's alpha is applied without an offscreen buffer (`ModulateAlpha`), and with animations off the lake and the Home hero don't follow the scroll.
Why: steady redrawing and buffers cost frames on the S7. The lake's screenshots were recorded again: the alpha rounds differently, nearly always by one or two colour levels.

### D-305: A widget's face is a drawing (M18)
Decision: `WidgetInk` in the design system draws the surface and the words of every widget with our tokens, font and art. The widget gets them as pictures; the heart, the badge and the animations are views on top. TalkBack reads the picture's description. The app's own previews use the same drawing. Sizes are exact (`SizeMode.Exact`), so nothing is stretched.
Why: a launcher has neither our font nor gradients or glows. Glance's own text would look like any other widget.
Picture budget (review M18 M3): one update, all sizes it carries, stays under 3 MB. The surface is drawn at 1.25 px per dp at most (soft gradients, stretched anyway; its hairline edge is drawn with the words, so it stays sharp), the words and art at up to 3 px per dp, within what the surface leaves of 1.45 MB per size, which only large widgets fill. Launchers limit the picture memory of a widget and show "Problem loading widget" beyond it.

### D-306: Widgets move once, never in a loop (M18)
Decision: an echo around the heart, sparkles over the date cards, a pulse while a heart is on its way and a burst when it arrived. Each plays once when the widget comes into view or changes. They start and end invisible, so with animations off nothing is missing.
Why: a loop on the home screen costs battery all day (D-264).

### D-307: The countdown widget counts days (M18)
Decision: "3 days", then "Tomorrow", then "Today" with the time. No hours or minutes.
Why: a widget is not drawn every minute; a number of hours would soon be wrong.

### D-308: Silent `refresh` pushes for what pushes nothing (M18)
Decision: a feeling that ends, a second answer of a day, a changed date or a type the partner switched off sends one silent message per event, which shows nothing. The sync job of a closed app waits for the session before it fetches.
Why: without it the widget would say something old until the six-hour refresh. Android can delay silent messages (they are not urgent), so these take longer than a visible push.
Since D-315 only a phone with a widget on it is woken.

### D-309: "Deniz is waiting for you" follows the cards (M18)
Decision: it shows whenever the partner answered a question I have not. The number under it counts all my open ones.

### D-310: Widgets have a page in Settings (M18)
Decision: Settings, App, Widgets shows all four, adds them to the home screen and changes the style of each placed one.
Why: Android 8 to 11 opens the style page only while a widget is added, so the style could never be changed later on the S7.

### D-311: Style per widget, kept when Premium ends (M18)
Decision: each placed widget keeps its own style on this phone. Without Premium a glass or warm widget shows the love style and gets its own back when Premium returns. The locked styles can be looked at, not used.

### D-312: Darker widgets (M18)
Decision: the love and warm gradients lie under a layer of night, and the glows on glass are fainter (Burak, 2026-12-23: a bit darker tones).

### D-313: The preview pictures are test goldens (M18)
Decision: `WidgetPreviewImagesTest` draws the pictures of the widget picker (Android 8 to 14) into `widget/src/main/res`, in both languages. Android 15 and later get live previews with the couple's own data.
Why: a preview can't drift from the widget.

### D-314: New dependencies: Glance, `work-testing` (M18)
Decision: `androidx.glance:glance-appwidget` 1.2.0 with its test library (named in the design), and `androidx.work:work-testing` for tests only (the sync and widget jobs).

### D-315: Silent pushes only to phones with a widget (review M18 M1)
Decision: `UserPreferences.widgetsPlaced` follows the receivers and every redraw. It goes to the server with the push token (`push_tokens.widgets`, `set_push_token_widgets`) at each registration and, as a job of its own, when it changes. `enqueue_widget_refresh` requires it, and the phone ignores a `refresh` while it is off. This updates D-308.
Why: every partner phone was woken for a full sync, widget or not.

### D-316: A session that is still unknown is tried again (review M18 M2)
Decision: `SessionRepository.awaitSession` answers `Unknown` when the stored session isn't read within the limit. `SyncWorker` then returns retry, `WidgetDataRepository.refresh` reports a failed run and the token registration tries again; signed out still ends the job.
Why: a slow cold start under Doze read as signed out, and the push was dropped.

### D-317: A widget's moment carries how the phone writes things (review M18 M5, L1)
Decision: `WidgetMoment` has the language, the time zone and the 12/24-hour setting, read at every tick; the running composition builds its words from them, and `WidgetRefresher.start()` ticks. Times use the calendar's rule (`EventTimes.clock`). A phone without a pattern for the countdown's date uses the medium date.
Why: a session that was still running kept the old language and zone, and the widget ignored the 24-hour switch.

### D-285: The day starts between 00:00 and 11:59 (review M17 H1; extends D-254)
Decision: the server refuses a day start from 720 minutes on, and the app says why instead of saving it. Couples that had one are moved to 04:00 (Burak's choice for an exact time), from the next day and without a feed row. New couples still start at 00:00, the column default, which was not changed.
Why: a day is dated by the calendar day it starts on, so an evening start dated most of the day with yesterday and split Tonight.

### D-286: The export holds what I wrote in earlier couples (review M17 M1, M3; extends D-257)
Decision: `export_my_data()` adds `earlier_couples` and my own extras, read by SECURITY DEFINER helpers that filter on the caller. A partner's memory appears with its title beside my side or my photo, nothing else of theirs. An event I answered has its title only if I wrote the event or still share the calendar.
Why: after unpairing the row policies hide the couple, but a person may ask for what is stored about them.

### D-287: The unpair push is quiet, not silent (review M17 M2; see D-207)
Why: it has no feed row, so a silent one was never seen.

### D-288: One new export in ten minutes (review M17 L11)
Decision: asked again within 10 minutes, `export-data` answers a new link to the last file instead of building another, unless I joined or left a couple in between: the file name carries `membership_stamp()`, and only a file with today's stamp is answered again. So the export right after unpairing is a new one, with `earlier_couples`. Other changes can be up to 10 minutes late.
Why: a loop or a stuck retry could fill the bucket.

### D-289: Small choices of the M17 review (L4, L8)
Decision: Edit profile keeps uploading a picked photo at once and now says it is saved already (L4). When the partner's name is blank, the word "unpair" ("trennen") is typed instead (L8).

### D-295: Loops and drawings rest, and visibility is told only when it changes (review design polish M1, L1; extends D-264, D-279)
Decision: `onVisible` calls back only when an element comes on or leaves the screen. The gradients of the joined faces, the scenes' halos, the love button's glow and the envelope are made once per size and colour; a frame moves or fades them.
Why: a scroll frame or an animation frame should allocate next to nothing on the S7.

### D-296: The entrance plays once per visit of the app, the hero picture is decoded once (review design polish M2)
Decision: the Home hero, `cardIn` and the lake card remember in saved state that they have entered, so coming back (another tab, back from a detail) shows the end state in the first frame; a fresh start plays it. `HeroPicture` decodes `home_hero_bg` off the main thread on first use and keeps it for the process; until then the page colour stands there. Screenshot tests decode it up front.
Why: the tab switch to Home faded in from black and decoded a 1400 px picture on the main thread every time.

### D-297: The hero's evening ends with the couple's day, and its hour ticks (review design polish L2)
Decision: the evening runs from 18:00 on this phone until the next couple day starts (not until 05:00). Home reads the time at every full hour and at the day start. The greeting keeps its fixed parts of the day.
Why: a Home left open kept its old greeting, and the day's rating could be asked for a day that had just begun.

### D-298: Answers that were opened are not suggested again (review design polish L3)
Decision: the phone remembers the set whose reveal was opened after both had answered all of it (a reveal opened earlier leaves answers to come). The hero then offers no button instead of "You both answered. Go and look."; rating the day still comes first in the evening. "Send an appreciation" was not used: its line says that the partner is still answering.
Why: the hero sent people to answers they had read.

### D-299: Small choices of the design polish review (L4, L6, L8)
Decision: without a start date the streak number on the hero opens Us (no second pill). The month on a date leaf uses the light tint of the event's colour. `FloveCard` keeps its press scale of 0.985 and the design system says so; `cardClick` tiles stay at 0.97. `GameColors` mirrors the default theme colours and says so.
Why: 0.985 is what Burak has on his phone; a second theme does not exist.

### D-318: The export keeps the spots of my earlier memories (M20 on top of review M17; extends D-286)
Decision: next to `memory_places` (the memories of the couple I am in) the export has `earlier_memory_places`: title, day and spot of memories I made in couples I left, read by a SECURITY DEFINER helper that filters on the caller. Positions and our places are deleted with the unpair (D-270), so there is nothing of them to export then.
Why: `earlier_couples` has my memories with the name of the place, but knows nothing of the spot; the row policies hide it after an unpair.

### D-319: The map follows "Remove animations" too (M20; extends D-278)
Decision: MapLibre moves its camera itself, so the map asks `rememberAnimationsEnabled()`: with animations off it jumps instead of flying, faces don't glide, and a ring that is on its way disappears. Every other movement of the location screens asks the same switch. The map pins scene is the one M19 drew.

### D-320: "Always share location" (M20, Burak's phone test; changes the design's "no background tracking")
Decision: a third way to share, chosen by each of us alone. A foreground service with a lasting notification tells the position every minute, also with the app closed. It needs Android's "Allow all the time", explained first; without it the mode can't be chosen. A job every 15 minutes, a restart and opening the app bring a missing service back.
Why: Burak asked for it. One minute with the app closed is only possible with such a service, and its notification keeps the promise "you always see when you share".

### D-321: A trip borrows my mode and gives it back (M20, Burak's phone test)
Decision: "On my way" on the map opens a sheet that explains it, then switches my mode to "On my way only". When the trip ends (together, Stop, pause, time up) the mode from before returns by itself. The partner's mode is never touched. The longest trip is 8 hours instead of 2.
Why: staying in "On my way only" after arriving would silently end the sharing somebody chose before. Two hours would end a train ride before "until we are together".

### D-322: What "together" and "near" mean (M20, Burak's phone test; replaces the 150 m of the design)
Decision: together is within 50 m, or as far as both phones may be wrong, up to 150 m; near is within 1 km. The server decides with the partner's last known position and pushes "is almost there" once and "has arrived". In quiet hours both come without a sound. Only the arrival has a feed row.
Why: a plain 50 m is often missed indoors, where phones are unsure by 40 m or more, and the trip would never end. The server knows both positions, so it works while the partner's app is closed.

### D-323: The last position stays for a week (M20, Burak's phone test; changes D-269)
Decision: a position told by "always" or "while we're both on" stays for 7 days instead of 24 hours, with "Last seen ..." on the map. Pausing, stopping, losing Premium and unpairing still delete it at once, and there is still no history.
Why: with a partner's app closed the map should show where they were last, and a day without opening Flove is normal.

### D-324: The dev APK carries only phone processors, compressed (M20, Burak's phone test)
Decision: release and Flove B builds pack the map's native code for ARM only (64 and 32 bit), and it is compressed in the APK. The debug build keeps x86 for emulators. The APK is about 15 MB instead of 50.
Why: MapLibre brings about 11 MB of native code for each of four processors, stored uncompressed by default. Phones use one of them; the two for emulators never. Dropping 32-bit ARM would save another 3 MB but shut out cheap phones that still use it.

### D-325: A position is read with decimals, and the sharing service never starts where it may not run (M20, Burak's phone test)
Decision: `accuracy_m` is a decimal number in the app, as it is on the server; test positions have decimals too. The service is not started without a location permission, nor on Android 14 from the background without "all the time", and it doesn't end while a new start is on its way.
Why: the app read the accuracy as a whole number, so the first real GPS reading (14.7 m) made every answer about location unreadable: "Couldn't load this", and a map without pins. The tests only used whole numbers. Android ends an app whose service is started and gone before it shows its notification.

### D-326: The real map is tested on emulators (M20)
Decision: `core/map` has a small device test that opens the real map with real tiles, looks for both pins and opens and leaves it several times. `.github/workflows/map.yml` runs it on Android 8 and 14 when the map module, the library versions or the workflow change. New test dependency: `androidx.test:runner`.
Why: every other test draws a sketch in place of the map, so nothing saw the real one before Burak's phone did. The emulators run with OpenGL ES 3.1 (`-gpu swangle`), as phones have it: with the plain software graphics (3.0) pins, city names and dashes are not drawn.

### D-327: Places are private and always about the partner (M20, Burak's phone test; replaces the "whose arrivals" of D-272)
Decision: a place belongs to its maker, who alone sees it and is told when the partner arrives or leaves. The choice "Both of us / Only me / Partner" is gone; each of us has up to 5. The feed row is only for the maker. The partner's phone needs the circle to notice an arrival, so it gets the position and size, never the name, and the app shows nothing of it. The partner still learns that places exist: one line in "The promise" says so for both, and their Location screen asks for "Allow all the time" when a place needs it, without saying which.
Why: Burak wants to mark places for the other without them being seen. Android gives the needed permission only on the phone that is watched, and nobody should be followed without knowing that it can happen.
Existing places: "Both of us" and "Partner" stay with their maker, "Only me" goes to the partner, who was the one told.

### D-328: Starting a trip tells the partner (M20, Burak's answer; changes D-271)
Decision: "Deniz is on the way" as a push that opens the map, once per trip and not when we are already together. No feed row; "almost there" and "has arrived" replace it. In quiet hours it comes without a sound.

### D-329: "Places" in Memories needs Premium (M20, Burak's answer; replaces D-273)
Decision: the map of memories and choosing where one happened are premium, checked on the server. Free couples see what it is and a way to Premium. A spot chosen before stays when premium ends, survives edits and can be taken off.

### D-330: Leaving "Always" ends the background service at once (M20, Burak's phone test)
Finding: after switching from "Always" to "While we're both on", Android's sharing notification stayed. It did not happen on an emulator, but two ways to it were in the code: a slower, older answer of the server could overwrite the new choice on the phone, and a service that started during the switch kept its notification for up to ten seconds while it waited for work. The first one fits what Burak saw, but is not proven to be it.
Decision: the phone ignores answers older than the last change; the service stops as soon as my own choice needs no background, is told so directly, and takes its notification away before it ends. "Nothing read yet" is not such a choice, so a restart by the system still works.

### D-331: A pause or a stop is kept on the phone until the server knows (review M20 H1)
Finding: without a connection a pause failed, the notification came back within 15 minutes, and a later connection went on sharing.
Decision: the phone keeps the wish (pause, stop trip, or no longer sharing) with the user's and the couple's id and treats it as true at once: the service, the live reports, the places and the 15-minute job all stop. A job with a network constraint and growing waits tells the server; a definite refusal, a sign-out and an unpair remove it. "Go on" takes back a pause nobody heard of, also offline. A new yes or a new trip goes to the server after the wish, never before it. The screens say that the partner hears about it later.

### D-332: How old a position may be for "together" (review M20 H2; extends D-322)
Decision: 10 minutes for the button, for a start and for a trip that has not been apart yet; 24 hours for ending any trip or telling "almost there". Between the two, a trip that was apart still ends at the partner's last position, so arriving at somebody whose Flove is closed works. My running trip always shows "Stop trip", so an unsure "together" never hides the way out.

### D-333: Places go on in "On my way only" (review M20 M1, Burak's decision)
Finding: "On my way only" said that nothing is shared until the next trip, but places still told arrivals and departures.
Decision (Burak, 2026-12-24): places keep working in every mode. The two texts say so instead. A pause and "Stop sharing" still stop them.

### D-334: A pause closes an open arrival (review M20 M2)
Finding: whoever paused at home and went on somewhere else stayed "at Home" on the map, and the next arrival there was dropped as "the same thing twice".
Decision: a pause, a no and the end of premium set `location_consent.places_closed_at`; switching a place off sets `places.closed_at`. Arrivals before that no longer count. Nobody is told a departure for it, and the events stay for the export. Going on while still at the place tells the arrival when Android reports the circle again. On the phone, a departure missed during a restart or while location was off is told when the circles are set up again and the phone is clearly outside.

### D-335: The mode is called "While Flove is open" (review M20 L4)
Decision: "While we're both on" said more than it does: one of us is enough. EN "While Flove is open", DE "Solange Flove offen ist".

### D-336: A map card on Home, and light on two more headers (M20, Burak's phone test)
Decision: Home has a card "Our map" before "Coming up". Once both said yes (also while paused) it opens the map, with the Location page under it, so Back leads to the settings of sharing; before that, or without Premium, it opens the Location page. The Location page (sky and violet) and the Explore tab (indigo and peach) have the soft light of the Us header. "Your battery level goes along" is gone from "The promise"; the battery is still shared and shown on the map.
The card shows real streets behind its text (Burak asked for a crop of the map): a neutral city in our dark style, made a little lighter, without names. Its OpenStreetMap credit stands with the open-source licences.
Why: Burak asked for all of it. The map was three taps away.

### D-340: DevTools opens from Settings only (phone test 2026-12-23, replaces the button of D-49 and D-60)
Decision: the floating "Dev" button is gone. A tester opens DevTools from Settings → Developer. After an unpairing, Settings opens from the gear on the Pairing screen. An account that never paired stands in set-up, not on the Pairing screen, so set-up's Pair step has the same gear, for everybody: they can also sign out, change the language or delete the account there (review phone test H1). The first three set-up steps have none.
Why: Burak asked for it. D-49's reason for a global button (an unpaired tester never sees Home) is met by the two gears.

### D-341: Faster checks, tests and builds (2026-12-24, extends D-210)
Decision: work is not done twice, and what is left runs side by side.
- **Tests:** screenshots wait on the test's own clock instead of sleeping; test JVMs use the quick compiler; big screenshot modules use several JVMs; `core:testing` sets API 35, so a module starts one simulated Android and not two. CI deals the modules out over four machines (`-Pflove.shard=<i>/4`).
- **Tests removed:** 67 tests and 60 reference pictures that showed what another test shows, repeated a constant or covered tester-only pages. The rules for new ones are in `docs/design/10-testing.md` §7.
- **Lint:** the debug variant for every module, main code only. The release variant was the same code compiled and analysed again. detekt has one task per module.
- **KSP** runs without its own incremental mode: with it, the check before a push failed on every second edit of a module that `:app` uses, until a clean build.
- **The coding agent** runs `quickCheck` before a push: the changed modules only. The modules that use them, and Android lint, are CI's job.
- **CI:** no screenshots in the checkouts that don't read them; the version code changes for the APKs only, because it made every run compile, test and lint `:app` again; the dev APKs stay when a push changes nothing in them; a merge publishes at once when the PR's full run passed on exactly the same files; a run deletes the caches it replaced, because the repository was over GitHub's 10 GB and master's caches were the ones dropped.
What stays: every module, every lint rule and every remaining test still runs before a merge, and R8 still runs on every dev APK (*changed by D-342: on master only*).
Accepted: a mistake in a module that uses the changed one shows in CI and no longer on the agent's machine; lint no longer reads test code.
Why: Burak asked for much shorter test and build times. A full run took 15 to 17 minutes, and the numbers are in the PR.

### D-342: Preview APKs are not shrunk (2026-12-24, changes D-341)
Decision: CI builds the dev APKs of a pull request without R8 (`FLOVE_SHRINK=false`). Every build of master has R8, like the store build. Gradle also keeps trying for about a minute when a library server says "too many requests".
Accepted: a problem that comes from shrinking shows only after the merge, in the master build or in the release on the phone (docs/design/11-ci-cd.md §3). The previews are about twice as big.
Why: Burak asked for it, R8 was the longest step of a full run. The first run after #57 started without caches, and Maven Central refused one of its seven jobs.

## Music (planning, 2026-12-24)

### D-S01: Music is seven milestones, no longer optional
Decision: M21A share links, Today's song, Song of the moment and Our songs; M21B Spotify as the player; M21C search and songs on moments; M21D Hum it; M21E Guess the song; M21F the Spotify account; M21G Listen together. All before M22.
Why: Burak wants all of it soon, and to try what the APIs offer. The first part is the most useful one, needs no setup and carries the others.
Instead of: one optional milestone with Spotify search.

### D-S02: The server looks a song up; the phone sends only the link
Decision: title, artist, cover and length live in `music_tracks`, written by the Edge Function from the service's answer. Own words on the song win over them. For the current song, title and artist from the Spotify app on the phone become own words only when the lookup has no answer.
Why: the old app took title and artwork address from the phone unchecked. One row per YouTube track also carries its Spotify version.

### D-S03: Spotify first, YouTube Music as a guest
Decision: search, the add buttons and playing are Spotify's. A link shared from YouTube Music is a full song in Flove, and plays in Spotify when Spotify has the same one (looked up once), else it opens in YouTube Music. YouTube's search is a second button.
Why: Burak wants Spotify as main player and source (2026-12-24). A shared link should still never be refused.

### D-S04: Names and covers without a key
Decision: M21A uses the services' open oEmbed addresses; with keys the same lookup adds artist and length.
Why: M21A can be built and tested with no setup.

### D-S05: The sound comes from the Spotify app
Decision: Flove starts and steers Spotify through App Remote and has no player of its own, embedded ones included. Without Spotify Premium, Play opens the song in Spotify; every feature has its line in `14-music.md` §5.8. Memories and letters can start their song by themselves, off by default. A song in a sealed letter stays secret until the letter is delivered.
Why: Burak: "app don't need to stream the music, spotify does that". One player also means one place to pause, sound with the screen off, and a third less to build. Starting by itself is lovely when wanted and a shock when not.

### D-S06: Official APIs and kits only
Decision: Web API, App Remote, Spotify's broadcast on the phone, YouTube Data API. No audio is downloaded, no unofficial address is called, one key per service.
Why: they keep working, and the build stays simple.

### D-S07: Songs are free, Hum it has a weekly limit (proposal)
Decision: Hum it: 3 hums a week per person free, no limit with Flove Premium; guessing is always free. All other music parts are free.
Status: Burak's to change until M21D is built; the final split comes with M24.

### D-S08: One round for both guessing games
Decision: `guess_rounds` holds hums and clips; guess, reveal and "Does it count?" are the same screens. The sender decides if a guess counts.
A clip is played by the listener's own Spotify in a full-screen round. The title can still be found in Spotify's notification by somebody who looks; that is said in one line, and Hum it is the round that hides everything. "Who sent it?" asks for sender and month, so a visible title gives nothing away.
Why: half the work, and one habit to learn. No AI judges a guess.

### D-S09: Listening now is a choice, and leaves no trace
Decision: every part of the Spotify account is its own switch, off at first, and says what the partner sees. Nothing somebody listened to is stored; Flove asks only while the partner's Home is open.
Why: seeing what somebody listens to is close to them, and it can also feel like being watched. The same care as for location (M20).

### D-S10: The server's clock keeps both in step
Decision: Listen together shares position and server time, and each phone's Spotify plays and is corrected by its own Flove. Without Spotify Premium on one side, that side sees the song and is not in step.
Why: no sound is sent between the phones. A second of difference is fine across two countries.

### D-S11: The numbers are M21A to M21G
Decision: letters after M21, like M04A. The old `M21-soundtrack-optional.md` is replaced.
Why: M22, M23 and M24 are named all over the docs, reviews and code; moving them a second time would make those references wrong.

### D-S12: Song of the moment is one row, and quiet
Decision: one song per person that the next one replaces, right below Today's song on Home. No history, no push, no feed row; a heart keeps it in Our songs. Each sees the other's latest. Listening now (M21F) is a live line on the same card, never a second card.
Why: Burak wants a place that changes whenever one of them likes. Something that changes ten times a day must not ring ten times a day.
Instead of: one shared song that both overwrite, where an update would wipe out the partner's.

### D-S13: The current song: broadcast first, then the kit
Decision: M21A reads Spotify's broadcast on the phone ("Device Broadcast Status"), M21B reads the player through App Remote and is the main way from then on; the Web API (M21F) adds songs that play on another device. Always on a tap, never by itself.
Why: the broadcast needs no key and no dashboard, so the button can be tried in the first milestone. It is off by default, called a beta, and reported missing on some phones, so it can't stay the main way. App Remote needs one yes and no Spotify Premium for reading.
Instead of: Android's notification access, which sees every notification of the phone.

## M21A decisions (2026-12-24)

### D-343: Google's Maven Central mirror in every session (extends D-16 and D-79)
Decision: `CLAUDE.md` names the mirror as the one approved route, and `docs/setup/claude-code-environment.md` holds both init scripts. The second one is new: `build-logic` names no plugin repositories, so its Kotlin artifacts still went to Maven Central, which answers 404 in the sandbox.
Why: Burak asked for it; every new session met the same problem. The repository and CI still use Maven Central.

### D-344: Which place is chosen when I already picked today's song (M21A)
Decision: "Song of the moment" is chosen, and the first line reads "Make it today's song instead", as `14-music.md` says. Step 4 of the milestone's phone test says "Only to Our songs"; the design wins.
Why: the design is the source of truth, and a second song on the same day is usually what is playing now.

### D-345: How the phone and the server split the songs (M21A)
Decision: the phone works out Today's song from its own song list and the couple day; it does not call `today_songs()`, and it does not ask the function's `config` yet. `set_moment_song` takes an optional time, used only by Undo and by a changed line, so a song keeps its own time. Keeping a moment that is already in Our songs under the same person changes nothing and counts as kept.
Why: Home works offline and changes at the day's start without a request. Undo must not make an old song look new.

### D-346: When a Spotify song counts as playing (M21A)
Decision: Spotify said it plays, and less time than the song is long has passed since it began. Otherwise the button opens "Spotify is quiet right now" with the last song, or the three set-up steps when Spotify never said anything.
Why: when Spotify is closed it says nothing more, and an hour-old song would look like the current one.
Open: nobody has tried yet whether the broadcast reaches Flove on the two phones, and whether the last one arrives when Flove opens later. The phone test answers it. The German name of the setting ("Geräteübertragungsstatus") comes from one web page, so the step also gives the English name.

### D-347: The song screens live in `feature:music`, Home and Us show its cards (M21A)
Decision: `feature:home` and `feature:us` depend on `feature:music`, like they do on `feature:rituals`.
Why: one module knows songs; the cards bring their own view model.

### D-348: `androidx.palette` for the page's glow (M21A)
Decision: one small new dependency of `core:designsystem`. It reads a colour from a cover for the glow behind a song.
Why: our own average of the pixels gives grey for most covers.

### D-349: The music milestones are stacked pull requests (M21B to M21G)
Decision: Burak asked for one PR per music milestone, each on top of the one before. CI therefore also runs for PRs whose base is a branch `m21*`. The database is only deployed for a PR whose base is `master`.
Why: `supabase db push` refuses a branch that lacks a migration the database already has, so two PRs at different heights of the stack would block each other.
Consequence: the dev APK of a stacked PR talks to a server without that milestone's tables and functions. After the PR below is merged, the next one is retargeted to `master` and gets `master` merged in; that push deploys its backend and builds the APK for the phone test.
Instead of: one milestone PR at a time (`CLAUDE.md`).

### D-350: Spotify's App Remote 0.8.0 (M21B)
Decision: the newest release of `spotify/android-sdk` (June 2023, Apache License 2.0), downloaded by Gradle from the GitHub release under a fixed version. `gradle/verification-metadata.xml` holds its SHA-256; every other library is untouched by that check. It needs `gson` (2.15.0). Both are only in the new module `core:spotify`, which also keeps the kit's classes through R8. The app's licence list names the kit and shows Spotify's own notice.
Why: the kit is on no Maven repository, and a file of 2023 in a public repository would be somebody else's binary in ours.

### D-351: No redirect entry in the manifest (M21B)
Decision: the redirect addresses `flove-spotify://callback` and `flove-b-spotify://callback` are build fields and are only told to Spotify's kit.
Why: the kit gets Spotify's answer itself, nothing opens that address. A manifest entry would add a door to the app that nobody uses. The sign-in of M21F does need one, with its own address.

### D-352: How the player looks and where it stands (M21B)
Decision: while a song plays, its record slides out from behind the cover and turns, and the light around it breathes. The mini player is not see-through like the tab bar. It stands on the five tabs and in Our songs, on no other page. In Our songs only songs that can start from here have a play button; the row itself opens the song.
Why: on glass two texts lay over each other. On other pages the bar would cover their buttons.

### D-353: What counts as "the song Flove started" (M21B)
Decision: Flove's own list goes on for as long as Spotify plays one of its songs, compared by id or by title, because Spotify may play another release of the same song. Any other song takes the mini player away. For eight seconds after the start the old song is still allowed.
Why: Spotify's player names the old song for a moment after a start.

### D-354: The song picker lies above all screens (M21C)
Decision: `core:ui` holds only the interface (`SongPicker`, `LocalSongPicker`); `feature:music` implements it, and `SongPlayerHost` draws it above every tab. The menu and "Paste a link" are a sheet, the search and Our songs are full pages.
Why: `core:ui` may not read data, and the memory editor, the letter writer and the share sheet need the same picker. The search needs the height above the keyboard.

### D-355: A picked song is looked up at once (M21C)
Decision: a tap on a result calls `resolve` before the song is handed over; when that fails, its title and artist go along as own words. Sharing from the search uses the same way as a shared link.
Why: the `music_tracks` row then exists before the memory or letter that shows it, on both phones. The server keeps the search's cached answer but writes no row for songs nobody chose.

### D-356: YouTube Music songs look for their Spotify version on the sender's phone (M21C)
Decision: `match` runs right after sharing, and for older songs on the first play where Spotify can start songs. "Is this the same song?" is asked once per phone and song.
Why: the two of us may answer differently, and the answer concerns only what this phone plays.

### D-357: When a memory's or letter's song starts by itself (M21C)
Decision: only with the switch on (off by default), with Spotify Premium and "Connect Spotify" on, and not on silent or vibrate, not while any app plays music, and not with TalkBack's touch exploration. It pauses on leaving only if that song is still the one playing. My own letters never start by themselves.
Why: a sound nobody tapped for must never surprise anyone.

### D-358: "Our song" may be changed by both, also a partner's song (M21C)
Decision: the menu of a song's page now also shows for my partner's songs, with that one entry. "Our song" has its own switch in the notification settings.
Why: it belongs to both; the plan lets either partner set it.

### D-359: The pgTAP file is 157 (M21C)
Decision: `157_song_moments.test.sql` instead of the plan's 151.
Why: 151 was taken.

### D-360: The phone makes a round's id, and sending is safe to repeat (M21D)
Decision: a hum is kept in the app's own folder with its words, and a worker sends it: draft, upload, send. The id is made on the phone, so each step can run again. The page closes at once and "Hum it" shows the hum as on its way.
Why: an answer that gets lost must not make a second round or use up a second hum of the week.

### D-361: Taking a hum back doesn't give it back (M21D)
Decision: the three hums a week are counted when they are sent, in a counter of their own. A round that is taken back or deleted still counts.
Why: otherwise the limit could be avoided, and the count would change on its own.

### D-362: A hum is kept only after the guess, and only as itself (M21D)
Decision: "Keep it in Our songs" works for both once the title is out. A kept hum can't be Today's song, Our song or the song of a memory or letter, and isn't part of "Play all".
Why: keeping it earlier would show the title. It is a voice, not something Spotify can start.

### D-363: The guesser's phone never gets the title early (M21D)
Decision: `round_list` leaves out title, artist and hint until the guess, and errors, feed and pushes never name them. The rounds are kept on the phone as one document, like the games.
Why: the plan asks for it, also for somebody who looks at the traffic.

### D-364: Hum it is one wide tile for now (M21D)
Decision: on Explore the tile spans both columns.
Why: Guess the song (M21E) becomes its neighbour; a gap until then looks unfinished.

### D-365: Finding the song and recording again stand side by side (M21D)
Decision: under the recording there is "Find the song", which opens the picker of M21C and fills in title and artist. The mockup has only "Record again".
Why: the plan wants the title from the search; typing by hand stays possible.

### D-366: Leaving with a recording asks first (M21D)
Decision: Back on the page with a finished recording asks "Leave without sending?". The recording is thrown away with the page.
Why: a hum is quickly made, but nobody wants to lose the good one by a slip.

### D-367: Sending a clip is one call (M21E)
Decision: `send_clip` makes the round and sends it. There is no draft on the server, unlike a hum, which waits for its recording.
Why: a clip is an id and two numbers, there is nothing to upload.

### D-368: "(feat. …)" and "Remastered" don't have to be guessed (M21E)
Decision: a guess counts at once when it equals the title without what stands in brackets or after a dash.
Why: Spotify's titles carry extras nobody says. Everything else is still up to the person who picked the song.

### D-369: Before the guess a clip is only kept by the one who picked it (M21E)
Decision: the guesser's list, the export and the table hold no title and no Spotify id before the guess. The id from `play_clip` stays in memory, and the mini player and "Add current Spotify song" are silent about that song until the round is solved.
Why: Flove itself must not give the song away.

### D-370: "Who sent it?" leaves hums out (M21E)
Decision: only songs of a service are drawn, and none that is sealed in a letter. 12 of them are needed.
Why: a hum always tells who sent it.

### D-371: A young list borrows months (M21E)
Decision: when Our songs has fewer than three different months, the question fills up with the months before.
Why: a couple that starts in one month still gets a question with three choices.

### D-372: At most three open rounds of "Who sent it?" (M21E)
Decision: a new round needs one of three open ones to be played by the partner. Starting while one waits for me opens that one.
Why: the partner shouldn't come back to a pile.

### D-373: The whole song as a bar only when its length is known (M21E)
Decision: the length comes from the song's data or from Spotify once it has played it. Without it, the page shows minute and second with steps of 1 and 10 seconds, and says that one listen brings the bar.
Why: Spotify's public data doesn't always name the length, and the plan asks for a way without it.

### D-374: Listening before sending is offered, not forced (M21E)
Decision: "Send" works without listening first. "Who sent it?" plays 10 seconds from 0:30.
Why: whoever knows the song knows the second. Half a minute in, most songs have started.

### D-375: Who may see what of a Spotify account is decided in one database function (M21F)
Decision: before each call to Spotify the Edge Function asks `music_access(user, need)`. It answers with the accounts it may use, and with none while a switch is off, the couple is over or the token broke.
Why: the rules are then in one place with pgTAP tests (`158_music_accounts.test.sql`), and a mistake in the function can't show more than the switch allows. The plan's test number 154 was taken.

### D-376: Every sign-in asks for the scopes in use together (M21F)
Decision: turning on a second part opens Spotify with the new scope and the ones allowed before.
Why: Spotify's documentation doesn't say whether a new yes keeps the scopes of an earlier one.

### D-377: `playlist-read-private` is asked for as well (M21F)
Decision: "Create it" asks for `playlist-modify-private` and `playlist-read-private`. The second is used for one call only: is the playlist still in the person's library?
Why: Spotify keeps a deleted playlist, it only leaves the library. Without that look Flove would go on filling a playlist nobody sees, and the plan wants the card to go back to "Create it".

### D-378: The playlist follows by differences (M21F)
Decision: Flove remembers which songs it put into the playlist, adds what is new and takes out only what it added.
Why: songs a person adds in Spotify stay, and a run that stops half way goes on where it was.

### D-379: The database keeps the playlists up to date, not the phone (M21F)
Decision: a song that comes, goes or gets its Spotify version marks the playlists of both. A job every 10 minutes (`music-playlists`) hands up to 20 marked ones to the Edge Function.
Why: it works with Flove closed, and it is the plan's "at most every 10 minutes per person".

### D-380: "My recently played" is a third switch, and disconnecting is a database function (M21F)
Decision: `set_music_sharing` got `p_recent` beside the plan's two, as in the mockup. `disconnect_music()` replaces the function's action.
Why: nobody else sees the list, but the person still decides whether Flove asks for it. Forgetting an account needs nothing from Spotify, so it also works while Spotify doesn't answer.

### D-381: Play all keeps using the queue; the playlist is for phones that can't start songs (M21F)
Decision: with Spotify Premium "Play all" works as before. Without it, "Play all in Spotify" opens the playlist.
Why: the queue keeps the filter, the order, "Shuffle" and the mini player. The playlist may hold the person's own songs and may be some minutes behind.

### D-382: The sign-in tab without a new library (M21F)
Decision: Spotify's page opens as a browser tab over Flove through the one extra that asks for it, without `androidx.browser`. `SpotifyAnswerActivity` takes the answer, brings Flove's task to the front, which closes the tab, and hands it on. Only the answer to a question this phone asked in the last 15 minutes counts, once.
Why: the library would only be used for this one call. A browser that doesn't know the extra opens a normal page, and the way back is the same.

### D-383: One session per couple, and the phones report themselves (M21G)
Decision: `listen_sessions` holds one row per couple, the songs are rows of `listen_queue`, and `private.listen_people` knows when a phone was last there and whether its song is loaded. The pgTAP files are 160 and 161, because 155 was taken.
Why: a second session at the same time makes no sense. The report every 30 seconds needs its own table, or each one would look like a change of the song.

### D-384: A song starts a second ahead, and waits for both phones (M21G)
Decision: the first song waits until both phones have loaded it ("Deniz is almost there"), 8 seconds at most. A start is set one second into the future of the server's clock.
Why: a phone that hears of a start needs time to tell Spotify. Starting late and jumping would be heard.

### D-385: Whoever leaves ends it for both; the music plays on (M21G)
Decision: "Leave", a minute behind other apps, or 90 seconds without a word end the session for both. The other phone's Spotify is left alone, the page says how long it was and offers the songs for Our songs.
Why: alone it is no listening together, and the acceptance criteria say leaving never stops the other person's music.

### D-386: The X closes the page and stays in; "Leave" ends it (M21G)
Decision: the X and Back keep the session, and the small bar over the tabs shows it. The page keeps the screen on.
Why: looking at a memory together while a song plays is the point. A dark screen would put Flove in the background and end the evening after a minute.

### D-387: One push per 15 minutes, and a quiet event for everything else (M21G)
Decision: a second invitation within 15 minutes and every change travel as `listen_changed`, which has no push and no row. `listen_joined` has a push of its own.
Why: `private.enqueue_push` pushes every type that has a text, also silent ones. A phone outside the channel still has to hear about a change.

### D-388: What is chosen in Flove or Spotify during a session is for both (M21G)
Decision: pause, next, a jump or another song counts for both, whether it was done on the page, elsewhere in Flove or in Spotify. A call or another app that takes the sound holds only my own side.
Why: the plan asks for it, and one rule is easier to keep in mind than one per place. The person on a call didn't choose anything.

### D-389: A button for the next song on the page (M21G)
Decision: the row "Next: ..." has a skip button, which the mockup doesn't show. The "Up next" page can fill the list up from Our songs.
Why: the plan wants "next" from both sides, and the mockup had no place for it.

### D-390: No table on the phone (M21G)
Decision: the session lives in memory and is read from the server when Flove opens. Room stays at version 18.
Why: without a connection there is no listening together, so nothing would be worth keeping.
