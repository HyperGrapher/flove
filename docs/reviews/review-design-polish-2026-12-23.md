# Review: Design polish, everything outside Explore (PR #34), 2026-12-23

**Scope:** PR #34 `design-polish` at `5512edb` (9 commits, 320 files, +3,144 / -841, of which 203 are screenshot PNGs), merged into `master` as `56a8604` on 2026-12-22, against `master` at `cc97ef7` (M15 merged). Read against `docs/plan/design-polish.md`, `docs/design/03-design-system.md` §Cards, §6, §7, §8, `docs/design/04-screens.md` (Home), `docs/design/13-explore-games.md` §11 and §12, decisions D-231 and D-232, the mockups `docs/mockups/04-home.html` (hero art `docs/mockups/assets/img/home-hero-bg.jpg`), `11-memories.html`, `14-us.html`, and the Explore mockups in `docs/mockups/explore-games/` as the visual bar. Every finding was checked again on the current code: `master` at `0f0e121` (M16 and M17 merged) and `origin/m19-art-motion` at `0575124` (M19 "Art and motion", open PR #45, which `m20-location` is built on).

**Method:** reading only, plus the screenshot baselines in the branch (modern-en, small-de and the hero at 160% text) and the PR's CI result (green: lint, unit tests, both APKs). No Gradle build, no `supabase test db` (the PR has no backend change), no phone run.

**Counts:** 0 critical, 0 high, 2 medium, 9 low. Three more items found in the PR are already fixed or replaced on `master` or `m19-art-motion` (see "Already fixed"); they are not counted.

**Where the fixes belong:** most items touch files that M19 (PR #45) changed as well (`LoveButtons.kt`, `SceneInk.kt`, `CardParts.kt`, `HomeViewModel.kt`, `HomeScreenshotTest.kt`, `03-design-system.md`, `art/README.md`) or need the same change in M19's new `LakeCard.kt`. The fix prompt therefore asks to run the fixes after #45 is merged, on a branch from the new `master`.

## 1. What is good

- **Behaviour really stayed the same where it matters.** Every door the old Home had is still there: the heart between the avatars still nudges (`JoinedFaces` → `HeroHeart`, same content description), the streak pill still opens Us, the Today card, On this day, the feeling card, Tonight, Thinking of you, Coming up and the notification pre-prompt keep their callbacks and conditions. The hero's next step only picks among actions the page already offers (`homeNext`, with a unit test).
- **The one logic change was asked for and is contained.** Live presence on Home (D-231) is approved by Burak, keeps `GamePlace.HOME` out of `GamesLive.partner` so Explore's "Play live" is not offered when the partner is only on Home, and has a test (`GamesRepositoryTest`). Presence errors stay silent by design ("presence is a nicety").
- **The old card images are gone with every reference.** `card_asset_1..3`, the three `card-asset-*.png` mockup files and `home-game-card-asset-*` in `art/source` are deleted; `git grep` finds no code, mockup or YAML reference to them on `56a8604`, `master`, `m19-art-motion` or `m20-location` (only the plan and two old fix prompts mention them in prose). Explore's three decks now draw their type mark with `animate = false`. The removed strings (`home_together_since`, `home_days_together`, `home_coming_soon_hint`, `pairing_invite_art`, `tonight_art_label`) are referenced nowhere, so nothing like the earlier S7 crash can come from this PR.
- **The shared pieces moved cleanly.** `Glow`, `glowSurface`, `tintedCard`, `rememberLoop`, `onVisible`, `keyframe`, `cardIn` and `cardClick` are now in `core/designsystem` with identical code; `GameMotion` and `GameColors` point at the new `FloveMotion` and `FloveColors` tokens, so Explore did not change by a pixel. New radii (`card`, `cardLarge`, `panel`) and sizes (`sceneCard`, `sceneSmall`, `sceneEmpty`, `heroHeart`) are tokens, not literals.
- **Loops are mostly well behaved.** `SceneArt`, `heartWaves` and `JoinedFaces` run only while on screen and with animations on, and stand still at a chosen rest phase; `cardIn`, `heroIn`, the hero art settle, the count-up and the tab pill all start at their end state with "remove animations". `SceneInk` builds its paths once.
- **No API above 26.** The new drawing uses `RadialGradientShader` with a local matrix, `Path.op`, `clipPath` and `PathParser`, all fine on Android 8; `GlassSurface` keeps its SDK check.
- **Strings:** every new string is in EN and DE (key sets match in home, us, letters, memories, pairing, rituals), du-form, no hard-coded UI text in feature code.
- **Small screens:** the 360 dp German screenshots I opened show no clipping or overlap: `Home_Page`, `Home_OnThisDay`, `Home_HeroLargeText_small_de_fs160`, `Memories_Timeline`, `Us_Active`, `Jar_Filled`, `Letters_List`, `Pairing_MyCode` (the smaller pairing hearts keep both share buttons in view). The toast now also clears the navigation bar.
- **Text tints:** body text stays `text`/`text2`; small accent text uses the new `*Text` tints. On a lit card `text2` stays above 6:1 and `violet2` above 4.2:1 even in the lit corner.

## 2. Recurring issues from earlier reviews

| Issue | Here |
|---|---|
| Day start 03:00 / time zone | No date logic changed. The hero's hour is the phone's hour taken only when Home's data changes, and its "evening" window ignores the couple's day start (L2). |
| Tab bar / keyboard / nav bar over buttons | Fine: Home, Us and Memories keep `contentBottomPadding` (with the action variant on Memories), the toast now adds `navigationBarsPadding()`. |
| Android 10+/13+ notification declarations | Unchanged. The pre-prompt only got a new look; its logic is the same. |
| Silent failures | Nothing new is swallowed; presence failing is silent on purpose (D-231). |
| API > 26 without a guard | None found. |
| Galaxy S7 Edge / Android 8 performance | Home never rests: the Thinking-of-you heartbeat runs off screen and recomposes every frame (M1); the whole entrance replays and the 1400 px hero picture is decoded again on every return to Home (M2); gradients are allocated in every animation frame (L1). |
| RLS, pgTAP, migrations | No backend change. |
| Strings EN+DE, tokens | Fine, apart from small drift in the docs (L8). |

## 3. Findings

### Medium

**M1. Home never rests on the S7: the Thinking-of-you heartbeat runs while it is off screen, and recomposes every frame.**

*The M19 review of the same day (review-M19-2026-12-23.md, M2) found the same heartbeat problem on PR #45. Its fix runs first, on `m19-art-motion`, so this item is mostly the `Loops.kt` part once that is in.*
The PR made loops stop off screen everywhere it added them (`heartWaves`, `SceneArt`, `JoinedFaces` use `onVisible`), but the big heart on the Thinking-of-you card still gets `pulse = animate` (`HomeRituals.kt:215-219`), and `animate` is always true in the app. `pulseScale` (`LoveButtons.kt:37-47`) starts a `rememberInfiniteTransition` whenever `active` is true and returns the value in composition, which `.scale(...)` (`:64`, `:93`) then reads. So as long as Home is open, at any scroll position, `BigLoveButton` recomposes 60 times a second and the frame is redrawn, under every lit card with its two radial gradients. The old Home had the same heartbeat, but the PR's plan promises "loops that stop off screen" for the whole app, and the waves around the same button already do. In addition, `onVisible` (`Loops.kt:42-43`) is `onGloballyPositioned { boundsInWindow() }`, which runs for every `SceneArt`, `JoinedFaces` and `heartWaves` on every scroll frame.
Why it matters: on the S7 a screen that never stops drawing costs battery and warmth, and makes every other animation on Home (the light line, the scenes, the count-up) more likely to drop frames. M19 (D-264) stops the heartbeat with animations off, but not off screen.
Still holds on `master` at `0f0e121` and on `m19-art-motion` at `0575124` (`LoveButtons.kt:37-38` there only adds the animations check).
Fix: give `pulseScale` the same visibility rule as `heartWaves`: `BigLoveButton` and `HeroHeart` track `onVisible` themselves and pulse only while visible and with animations on. Read the scale in `graphicsLayer { scaleX = …; scaleY = … }` from a `State`, not in composition, so a beat redraws one layer instead of recomposing the button. In `onVisible`, only call back when the value changes (keep the last value in the node), so a scroll frame costs a comparison. A Compose test: with the card scrolled out of view, the main clock advances 2 s and `BigLoveButton` does not recompose.

**M2. Every return to Home replays the full entrance and decodes the hero picture again.**
`heroIn` (`HomeHero.kt:180-191`), the art settle (`HomeHero.kt:146-148`) and `cardIn` (`Entrance.kt:35-59`) keep their progress in `remember`, not `rememberSaveable`. The Home tab's composition is dropped when another tab is shown (Navigation 3 keeps only saveable state), so each time Burak comes back to Home: the lake picture fades in from black over 1.4 s with a zoom, the greeting, faces, number, pills and the button rise in one after the other for almost a second (the button waits 360 ms, then fades for 600 ms while it can already be tapped), and the cards follow. The count-up does not replay, because it uses `rememberSaveable`, so the page is half "fresh" and half not. On top of that `painterResource(R.drawable.home_hero_bg)` (`HomeHero.kt:150-151`) is only remembered while Home is composed, so the 1400 × 787 WebP (about 4.4 MB as a bitmap) is decoded on the main thread on every return. On `m19-art-motion` the Today card's new `LakeCard` (`LakeCard.kt:79-80`) decodes the same picture a second time on the same page.
Why it matters: Home is the tab people open most; on the S7 a decode of that size on the main thread drops frames exactly when the tab switches, and a page that dims and rises every time feels slow rather than calm. The plan describes "a calm entrance", once.
Still holds on `master` at `0f0e121` and on `m19-art-motion` at `0575124` (where `LakeCard` doubles the decode).
Fix: play the entrance once per visit of the app, not per tab switch: a `rememberSaveable` "entered" flag in `HomeHero` and in `cardIn` (or a `key` that only changes when the data first arrives), so a return shows the end state at once. Load `home_hero_bg` once into an `ImageBitmap` kept in the design system (for example a small cache read off the main thread on first use, held while the process lives) and let `HomeHero`, `LakeCard` and Welcome's `Brand.kt` draw it with `BitmapPainter`. Screenshot tests stay as they are; add a Compose test that leaving Home and coming back shows the hero at full alpha in the first frame.

### Low

**L1. Gradients are allocated in every animation frame.** `JoinedFaces.lightLine` builds three new brushes per frame (`JoinedFaces.kt:174`, `:176`, `:181`), `halo` one more per face while the mint ring moves (`:151`), `SceneInk.halo` one per halo per frame (`SceneInk.kt:123`) although its comment says "a frame allocates next to nothing", `roundGlow` one per heartbeat frame (`LoveButtons.kt:109`), and the envelope one per frame while it opens (`Envelope.kt:66`). Each new brush creates a new native shader. On the S7 that is steady garbage while Home is open. Use `drawWithCache` (or cache the brush per size and colour) and change only the spot's offset with a `translate`, so a frame reuses its shaders.

**L2. The hero's hour goes stale and ignores the couple's day start.** `hour` is taken from the clock only when one of Home's flows emits (`HomeViewModel.kt:176` on `m19-art-motion`), so a Home left open at 17:55 still says "Hello" and offers "See answers" at 18:30, and "Still up?" can stay into the morning. The evening window (`HomeNext.kt`, 18:00 to 05:00) is fixed, while M17 made the couple's day start configurable (it can be after noon), so "How was today, really?" can appear minutes after a new couple day began. Tick the hour (a flow that emits at the next full hour, like the existing rollover timer) and base the evening window on the couple's day start, or at least end it at the day start instead of at 05:00. Unit test for `homeNext` with a day start of 14:00.

**L3. "You both answered. Go and look." stays all day.** `todayCardState()` stays `SeeAnswers` after the answers were read (there is no seen state), so the hero keeps sending Burak to answers he has already read, before 18:00 and again after he rated the day (`HomeNext.kt:45-46`). Remember on the phone which set's reveal was opened (DataStore, keyed by set id, like other "seen" marks) and fall back to `Appreciate` (or to no button) once it was.

**L4. Without a start date the streak loses its door to Us.** When `daysTogether` is null and the streak is above 0, the streak becomes the big number and the pill is left out (`HomeHeroSection.kt:46-62`). The old Home always showed the pill, which opens Us. Either make the number tappable to Us in that case, or keep the pill. (Small, since Us is one tab away.)

**L5. The streak flame lost its spoken label.** `WarmIconTile(FloveIcons.Flame, contentDescription = us_streak_card_cd)` was replaced by `SceneArt(Scene.Flame)` (`UsScreen.kt:323`), which is decorative, and `us_streak_card_cd` (EN and DE) is now unused. TalkBack reads "18-Tage-Serie" without saying it is the shared streak. Put the string on the card's semantics (or the title row) or delete it.

**L6. The month on a date leaf uses the raw event colour.** `DateLeaf` draws the month in `color` at 11 sp (`CardParts.kt:57-60`), on `card2` with a 26% glow of the same colour. For an anniversary (`kindColor` = `rose`) that is about 4.1:1 on plain `card2` and lower under the glow, below 4.5:1 for small text. Use the matching text tint (`roseText`, `amberText`, or a light mix for the calendar cyan) for the month and keep the raw colour for the strip.

**L7. The card `art` keys are dead since D-262.** M19 decided that all art is drawn in code and no images will be generated (D-262). The PR's `art = "home-today"`, `"home-feeling"`, `"home-tonight"`, `"home-thinking"`, `"home-next-together"`, `"us-streak"`, `"us-jar"` (for example `HomeRituals.kt:86`, `:162`, `:209`, `UsScreen.kt:317`, `:352`) and the `hasArt(art)` branch in `FloveCard` (`Cards.kt:88-91`) can now never be true for these cards, and the PR description's "Images you can generate" table asks Burak for seven images nobody will use. Remove the `art` arguments from the non-Explore cards (keep `ArtBackground` for Explore if its keys are still wanted), and drop the seven rows from `art/README.md` if they are still there.

**L8. Small drift between the design docs and the code.** `03-design-system.md` and the plan say a pressed card scales to 0.97; `FloveCard` uses `CARD_PRESSED_SCALE = 0.985f` (`Cards.kt:33`), while `cardClick` tiles use 0.97. `GameColors` now reads `private val shared = FloveColors()` (`GameStyle.kt:56`), a default instance outside the theme, so the games would not follow a change to the theme's colours. Pick one press value and write it in the doc; let the games read the colours from `FloveTheme.colors` where they draw, or keep the constants but say in a comment that they mirror the defaults.

**L9. Two checks of the plan have no screenshot.** The plan's §5 asks for the Home hero "also at 1.3× and 1.6× font size and with system bars". Only `Home_HeroLargeText_small_de_fs160` exists; there is no 1.3× shot and no shot with the status bar drawn, which is where `StatusBarShade` and the hero's `statusBarsPadding` matter. Add both (small-de), or note in the plan why they were left out.

## 4. Already fixed (not counted)

- **The overflow menu scrolled away with the hero.** The PR moved Premium and Notification settings into a menu inside the hero, so they were out of reach once Home was scrolled. Fixed on `master` by `b7c0e37` (M17): the menu is gone and Settings has its own place.
- **The heartbeat kept beating with "remove animations".** `pulseScale` ignored the system setting. Fixed on `m19-art-motion` by `6072f27` (D-264). The off-screen half of the problem is M1.
- **Today's questions card** (`FaceSteps` rows without spoken progress, a 76 dp scene squeezing the text column on 360 dp, a moving `Questions` scene beside the buttons). Replaced on `m19-art-motion` by `e019528` (D-263, the hand of cards); `FaceSteps` is deleted there.

Note: the grouped notification settings (`PushGroups.kt`) moved from `feature/home` to `feature/settings` in M17 and include M16's `checkin_done` and `date_idea_match`; `PushGroupTest` still checks that every switchable type is in exactly one group. Nothing to do there.

## 5. Decisions in the PR

D-231 (Home hero and live presence) and D-232 (one look, drawn in code) are reasonable and match the code. D-232's "small pictures are drawn" is taken further by M19's D-262, which is why L7 asks to remove the image hooks the polish left for later.
