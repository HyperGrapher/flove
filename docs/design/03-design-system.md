# Design system

The mockups (`docs/mockups/`, tokens in `docs/mockups/assets/css/flove.css`) define the look. This file turns them into Compose rules. All of it lives in `core/designsystem`; feature modules use only what is exported there.

**The one rule:** no raw colours, sizes, radii, font sizes or durations in feature code. If a value is missing, add a token here and in `core/designsystem`, and note it in `docs/progress/decisions.md`. A detekt rule (or a simple Gradle check that greps feature modules for `Color(0x` and `.dp` literals other than 0/1) enforces this from M01.

## 1. Mood

Dark only, warm and lively, playful but not childish. Rose is love and action, violet is ritual and calm, a warm peach gradient means premium. Big friendly type, rounded shapes, soft glows instead of hard shadows, one hero image per screen at most. No cartoon mascots, no confetti everywhere: celebration is saved for real moments (both answered, streak milestone, letter opened).

## 2. Colour tokens

`FloveColors` is an `@Immutable` data class provided through `LocalFloveColors`, and also mapped into a Material 3 `darkColorScheme` so stock components look right.

| Token | Value | Use |
|---|---|---|
| `bg` | `#0B0A10` | Window and screen background |
| `bg2` | `#111018` | Raised sections, inputs |
| `surface` | `#17151F` | Sheets, tab bar, dialogs |
| `card` | `#1C1A26` | Cards, list groups |
| `card2` | `#25222F` | Pressed and nested |
| `line` | white 8% | Card borders, dividers |
| `line2` | white 14% | Inputs, chips, stronger borders |
| `scrim` | `#08070E` at 72% | Behind sheets and dialogs |
| `text` | `#FCFCF7` | Primary text |
| `text2` | `#BDBACB` | Body, secondary (passes 4.5:1 on `bg` and `card`) |
| `text3` | `#8F8CA0` | Captions, timestamps (large text and non-essential only) |
| `rose` / `rosePress` | `#E8457A` / `#B8345A` | Primary accent |
| `roseSoft` / `roseLine` | rose 14% / 40% | Tinted fills, borders |
| `violet` / `violet2` | `#8B5CF6` / `#A78BFA` | Secondary accent, focus rings |
| `violetSoft` / `violetLine` | violet 16% / violet2 38% | |
| `blush` | `#FFD0E6` | Heart glyph tint |
| `peach` | `#FF9A76` | Premium, letters |
| `mint` | `#34D399` | Success, "both answered", online |
| `amber` | `#FBBF24` | Streak, warnings |
| `sky` | `#60A5FA` | Location, info |
| `error` | `#F87171` | Errors, destructive |

Gradients (`FloveBrushes`): `love` 135° `#E8457A → #C04BC0 (52%) → #8B5CF6`; `warm` 135° `#FF9A76 → #E8457A (60%) → #B83C9E` (premium only); `night` vertical `#1B1430 → #0B0A10` (hero backdrops). Gradient text (`grad-text` in the mockups) is a `Brush` on `TextStyle`.

Glows: `glowRose` = rose 55% blur 30 dp, y 10; `glowViolet` = violet 60%. Implement with a `Modifier.floveGlow(color)` that draws a blurred shadow on API 28+ (`Modifier.shadow(ambientColor, spotColor)`) and a soft radial gradient behind the element on API 26–27.

### Activity type colours

One colour per content type, used for feed icons, tiles, chips and notification accents. Exposed as `enum class ActivityType(val color: Color, val icon: ImageVector)` in `core/designsystem`.

| Type | Colour | Lucide icon |
|---|---|---|
| question | `#A78BFA` | `message-circle-question` |
| ritual | `#818CF8` | `moon-star` |
| mood | `#FBBF24` | `smile` |
| appreciation | `#F472B6` | `heart-handshake` |
| memory | `#E879F9` | `images` |
| letter | `#FF9A76` | `mail` |
| game | `#34D399` | `gamepad-2` |
| calendar | `#22D3EE` | `calendar-heart` |
| location | `#60A5FA` | `map-pin` |
| music | `#4ADE80` | `music` |
| nudge | `#E8457A` | `hand-heart` |
| streak | `#FBBF24` | `flame` |

### Game type colours (M14)

Each of the seven game types has its own colour, used for its mark, card edge, chips and reveal accents (inside Explore only; the feed keeps the `game` activity colour): Know Me `#A78BFA`, This or That `#FBBF24`, Who's More Likely `#F472B6`, Deep Talk Ladder `#E8457A`, Same Page `#22D3EE`, Wish List `#34D399`, Grow Together `#FF9A76`. Exposed as `FloveTheme.gameColors` (or an enum like `ActivityType`) in `core/designsystem`. Details and components: `13-explore-games.md`.

## 3. Typography

Font: **Plus Jakarta Sans** (SIL Open Font License), weights 400, 500, 600, 700, 800, bundled as TTF in `core/designsystem/src/main/res/font/` from the `google/fonts` GitHub repository (`ofl/plusjakartasans`). It covers German umlauts and ß, and the Turkish letters needed later (ğ ı İ ş ç ö ü). Do not use downloadable Google Fonts: the S7 Edge may lack an up-to-date Play services font provider. Put `OFL.txt` next to the fonts.

| Style | Size / line height | Weight | Letter spacing | Mockup class |
|---|---|---|---|---|
| `hero` | 34 / 39 sp | 800 | -0.025 em | `t-hero` |
| `title` | 24 / 30 | 800 | -0.02 em | `t-title` |
| `heading` | 20 / 26 | 700 | -0.01 em | `t-heading` |
| `section` | 17 / 24 | 700 | 0 | `t-section` |
| `body` | 15 / 23 | 400 | 0 | `t-body` |
| `label` | 15 / 20 | 600 | 0 | `t-label` |
| `small` | 13 / 19 | 400 | 0 | `t-small` |
| `caption` | 12 / 17 | 400 | 0 | `t-cap` |
| `eyebrow` | 11 / 14, uppercase | 700 | 0.12 em | `t-eyebrow` |
| `number` | 30 or 38 | 800 | -0.02 em | Big counters (streak, days together) |

Respect the user's font scale. Layouts must survive 1.3× font scale on the small device config (screenshot test, see `10-testing.md`). German strings run about 30% longer than English: never put a label in a fixed-width box.

## 4. Spacing, radii, sizes

- Spacing `FloveSpacing`: `s1` 4, `s2` 8, `s3` 12, `s4` 16, `s5` 20, `s6` 24, `s8` 32, `s10` 40 dp. Screen side padding is `s5` (20 dp); on screens narrower than 380 dp use `s4` (16 dp).
- Radii `FloveRadii`: `sm` 8, `md` 12, `lg` 16, `xl` 20, `x2l` 28, `full` (50%). Cards `xl`, hero cards `x2l`, inputs `lg`, sheets 28 top corners, icon tiles 14.
- Touch targets at least 48 dp (icon buttons are 44 dp visual inside a 48 dp target).
- Avatars: `xs` 24, `sm` 32, `md` 40, `lg` 56, `xl` 76 dp, 2 dp border white 16%; default fill is a violet gradient for me and a rose gradient for the partner when no photo exists, with the initial in 800 weight.

## 5. Components

Each component has a `@Preview` and appears in the **component gallery** (a devtools screen, and the screenshot test `GalleryScreenshotTest`). Names below are the Compose names.

### Buttons: `FloveButton`

One family, pill shape, three heights: `Small` 36 dp, `Medium` 48 dp (default), `Large` 56 dp. Label style `label` (Small uses 13 sp). Optional leading icon (20 dp). Press: scale 0.97 and darker fill, 120 ms. Disabled: 40% alpha. Loading: label replaced by a 20 dp progress indicator, width kept.

| Variant | Look | Use |
|---|---|---|
| `Primary` | `love` gradient, white text, `glowRose` | The one main action per screen |
| `Light` | `text` fill, `bg` text | Strong action on dark hero art |
| `Tonal` | white 8% fill, `line2` border | Secondary actions |
| `Soft` | `roseSoft` fill, rose text | Gentle actions (nudge, heart) |
| `Violet` | `violet` fill | Ritual actions |
| `Ghost` | No fill, `text2` | Skip, cancel, "Not now" |
| `Danger` | `errorSoft` fill, `error` text | Unpair, delete |
| `Premium` | `warm` gradient, white text | Upgrade only |

`FloveIconButton`: 44 dp circle, optional `filled` (white 6% fill + `line` border), optional badge.

### Cards: `FloveCard`

Every card is lit (D-232, the look Explore set): a soft light in the card's colour from the top right corner and a faint one opposite over `card`, a border in the same colour, radius `card` (22 dp; `Large` has `cardLarge`, 24 dp), padding `s4`. Variants name the colour: `Default` (violet, faint), `Violet`, `Rose`, `Indigo`, `Warm` (peach); `accent` takes any other one. `Flat` stays unlit. Pressing scales it to 0.985 (a large surface moves enough with less; small tiles with `cardClick` use 0.97).

- `edge`: a coloured line at the left, when the row is about somebody or something that waits.
- `scene`: a drawn picture at the right edge (`SceneArt`, 104 dp, 76 dp on compact screens). `stars` for the night cards.
- `art`: the name of a background image from `art/README.md`. Until the file exists the card shows its light and its scene.

`SceneArt` draws the small pictures of the app (question cards, moon, jar, envelopes, photos, calendar, hearts, flame, bell, bubbles, cloud, map pins) on a Canvas. They move gently while on screen and stand still with animations off. Empty and error states use one at 144 dp.

`GlassSurface`: for overlays on images (date pill, map controls). On API 31+ it uses `Modifier.blur` on a captured background (`graphicsLayer` render effect) at 14 dp with white 12% border; on API 26–30 it is a solid `surface` at 92% alpha. Same API for both; the caller never checks the SDK.

### Pills, chips, badges

- `FlovePill` (30 dp, 12.5 sp, 600): neutral, rose, violet, mint, amber, premium. Status labels ("Waiting for Deniz", "Premium"). Takes an icon with its own tint (the flame in peach on Home, the snowflake in sky on Us) and an `onClick` that makes it a button (Home hero streak opens Us).
- `FloveChip` (36 dp, 13.5 sp): filter chips with an optional count bubble. Selected = `text` fill with `bg` text and a rose count bubble. Horizontal scroll row with 20 dp side padding (feed filters, explore categories).
- `FloveBadge`: rose, min 18 dp, 10.5 sp 800. Tab bar and icon buttons.
- `Dot`: 8 dp status dot (rose unread, mint online, violet, dim).

### Streak and Us (M10): `core/designsystem`

Shared pieces of the streak card, the Us tab and the Jar. All of them are in the component gallery under "Streak and Us".

- `StreakWeek(days)`: seven 26 dp squares with the day letter under each. Done is the warm gradient with a check, Frozen is sky at 18% fill with a 45% sky border, Missed is `fillFaint`, Today is a dashed peach outline while the day is open. Oldest day first.
- `WarmIconTile(icon)`: 60 dp, `xl` radius, warm gradient, 30 dp white icon. The streak card's flame.
- `SpaceTile(icon, tint, title, subtitle, premium, premiumText, onClick)`: a card with a 40 dp `IconTile`, a bold title and a caption. The optional premium tag sits top end. Three in a row on Us.
- `StatTile(value, caption, accent)`: a card with a gradient number (or an accent colour) and a caption. Two in a row under "Together so far".
- `CoupleHeader(myName, partnerName, subtitle, myImage, partnerImage)`: both avatars at size Xl, names with a gradient "&", a soft rose and violet glow behind.

### Explore and games (M14): `core/designsystem/games`

All of them are in the component gallery under "Games". Every loop and burst stops, and every flip becomes a fade, with the system's animations off.

- **Style:** `GameType.color` and `.icon`, `TypeMark` (the moving mark of each type), `ArtBackground` (image with scrim, or the code-made placeholder), `ParticleBurst` (hearts, stars, confetti).
- **Explore:** `MoveHero`, `PickHero` (two decks to choose between), `PresenceStrip`, `InPlayCard`, `GameTypeCard`, `DeckCard`, `BigDeckCard`, `StoryCard`, `TypePlate`.
- **Pages:** `GameHero`, `StepList`, `KindNote`, `ModeCard`, `LevelRow`, `RoundRow`, `TypeTab`, `PromptRow`, `FoldCard`, `PlayedBox`.
- **Playing:** `GameTopBar`, `SegmentProgress`, `PartnerPill`, `PromptCard`, `ChoiceTiles`, `ScaleHearts`, `TwoWayPick` with `TimerRing`, `WhoPicker`, `RungLadder`, `WaitingOrbit`, `SealedStack`.
- **Reveal and results:** `FlipCard` with `RevealFront` and `RevealBack`, `VerdictPill`, `ReactionBar`, `RevealDots`, `AnswerBubble`, `ResultHero`, `SyncRing`, `ResultHeading`, `LearnedCard`, `AreaSyncBar`, `DebateRow`, `SharedChip`, `QuoteCard`, `ExchangeCard`.

### Music (M21A to M21G): `core/designsystem`

`SongCover(track, seed)`: the track's cover, or one of eight drawn covers in our gradients. `SongRow`: cover, title, artist, who, service. `Turntable`: the turning record of Our songs and the games. `MiniPlayer` (M21B). `Waveform`: bars of a hum (M21D). `MysteryRecord`: a turntable with a question mark, whose arm lifts between plays (M21E). `ClipBar`: the song as a bar with the chosen seconds as a window. `FacePicker` and `FaceResult`: two avatars as an answer. `CoverStack`: covers in a fan. `BeyondWideTile`: a door of Beyond games over the full width. Details: `14-music.md` §5.3.

### Inputs

`FloveTextField`: 54 dp, `bg2` fill, `line2` border, radius `lg`, label above in `small` 600 `text2`. Focus: violet border and a 4 dp violet 18% ring. Error: `error` border and message below. Password field with show/hide icon. `FloveTextArea`: min 110 dp, grows to 6 lines, counter at bottom right when a limit exists. `OtpField`: six 48 × 56 dp boxes, numeric keyboard, paste support, auto-advance.

### Selection

- `OptionRow`: question options. Min 54 dp, radio at left, selected = violet border and violet 16% fill.
- `MoodGrid`: 4 columns, 12 moods, each a tile with an icon and label; selected = violet soft fill, violet border, lift 2 dp, `glowViolet`. On 360 dp wide screens the grid stays 4 columns with 11 sp labels that may wrap to two lines.
- `HeartRating`: 5 hearts, 52 dp squares, selected filled rose.
- `FloveSwitch`: 50 × 30, rose when on. `SegmentedControl`: pill with 36 dp segments.
- `ProgressBar` (6 dp, `love` gradient) and `ProgressRing` (sweep gradient rose → violet, inner `bg2` disc).

### Structure

- `FloveTopBar`: transparent over content, becomes `GlassSurface` with a bottom `line` after scrolling 8 dp. Title `heading` 800 with an optional small subtitle. 44 dp icon buttons.
- `FloveTabBar`: **floating**, 12 dp side inset, 18 dp above the bottom inset, height 68 dp, radius 26 dp, `surface` at 86% (glass on API 31+), `line2` border, big soft shadow. Five tabs (Home, Explore, Feed, Memories, Us) with 22 dp icons and 10.5 sp 700 labels. Selected: `text` label, icon tinted `#FF9BBE`, a 44 × 28 dp `roseSoft` pill behind the icon. Feed tab shows a badge with the "Needs you" count. Content scrolls under it: every tab screen adds bottom padding = tab bar height + inset + 16 dp.
- `ListGroup` and `ListRow` (settings rows): min 58 dp, 36 dp icon tile, label + optional subtitle, trailing value or chevron or switch, dividers between rows, `Danger` variant.
- `IconTile`: 40 dp (or 52 dp large) rounded square tinted with an activity colour at 16% fill and 32% border.
- `SectionHeader`: `section` title + optional trailing "See all" in `violet2`.
- `FloveBottomSheet`: `surface`, 28 dp top radius, grab handle 40 × 4 dp, max 80% height. Use Material 3 `ModalBottomSheet` styled with tokens.
- `FloveToast`: in-app message 104 dp above the bottom, `card2` at 96%, auto-dismiss 3 s. Use one host per screen (`SnackbarHost` styled).
- `EmptyState`: a drawn `SceneArt` (`Scene.Cloud` when loading failed), title, body, optional button. Centered with 48 dp top padding.
- `LakeCard`: a card with a close, half see-through detail of the Home hero's lake over violet light (`LakeView.Sky` or `Horizon`); it settles in and moves slower than the page. For the daily questions only, so it stays special.
- `QuestionDeck`: today's questions as a hand of cards. Two dots per card (me, partner); a card both answered turns to its bright side with a heart, and my next card stands out. `StepAvatar`: a face with one arc per question.
- `AnswerOption`, `ThumbTile`, `CardFoot`, `TonePill`: the parts of a question card, in the tone of its kind.
- `ConsentFaces` (M20): two avatars with their answer and a lock between them; dots run from whoever said yes to the lock, and it springs open when both did. `ChoiceCard`: one of a few options with icon, title, line and radio. `StepSlider`: a slider with steps and a glowing thumb. `LiveDot`: a dot that breathes while something is live.
- There are no image placeholders: every picture is drawn in code (`SceneArt`, D-262).

## 6. Motion

Tokens `FloveMotion`: `fast` 120 ms, `medium` 240 ms, `slow` 400 ms; easing `standard` = `CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)`.

- Screen transitions: Navigation 3 default fade + 24 dp slide, `medium`.
- Content appears with `fadeIn + slide up 8 dp`, staggered 40 ms per item for the first 6 items only.
- Celebrations (both answered, streak milestone, letter opened): one-off heart burst built from Compose shapes (no Lottie dependency), max 1.2 s, skipped when the system "remove animations" setting is on (`Settings.Global.ANIMATOR_DURATION_SCALE == 0`).
- Floating hero art: 5 s up-down 6 dp loop, only while on screen.
- Entrances (`cardIn`, the hero) play once per visit of the app; a return to a page shows the end state at once.
- "Remove animations" is followed live: the activity provides `LocalAnimationsEnabled` from a `ContentObserver`, every loop goes through `rememberLoop` and stops, and pictures that follow the scroll stay put.
- Reveal: partner's answer card flips in (rotationY 90° → 0°, `slow`).

## 7. Icons and art

- Icons: **Lucide** (ISC licence), the same set as the mockups. Convert only the icons used into `ImageVector`s in `core/designsystem/icons/FloveIcons.kt` (a small Gradle task or a script under `tools/` converts SVGs from the `lucide-static` npm package or the Lucide GitHub repo). Stroke 2, 24 viewbox. Do not add `material-icons-extended`.
- Art lives in `art/` (sources and prompts) and is copied, resized and converted to WebP into `core/designsystem/src/main/res/drawable-nodpi/`. See `art/README.md` for the list and the images still to be generated. Until an image exists, screens draw their own light or a `SceneArt`; no "IMG" boxes.
- `home-hero-bg` is used on Welcome and as the full-bleed hero of Home. The old card images are gone (D-232); small pictures are drawn with `SceneArt`. Explore surfaces use background images with text on top (`13-explore-games.md` §12, `art/README.md`).
- App icon: adaptive icon built from `art/source/flove-app-icon.png` (foreground heart on transparent at 66% safe zone, background = `warm` gradient as a vector drawable), plus a monochrome layer for Android 13 themed icons. Legacy `mipmap` PNGs for API 26-27 are generated from the same source. Notification small icon: white heart silhouette vector from `art/source/notification-heart.png` (convert to a vector path; PNGs are a fallback).

## 8. Screen sizes

Design for a modern phone (about 411 × 891 dp, like a Pixel 8 or Galaxy S23) first. The Galaxy S7 Edge (360 × 640 dp at density 4.0, `xxxhdpi`, Android 8.0) is the floor and must look **decent**, not identical.

Rules for small screens (width < 380 dp **or** height < 700 dp, exposed as `LocalWindowClass.compact`):

- Side padding 16 dp instead of 20.
- `hero` text drops to 30 sp, `title` to 22 sp.
- Hero images cap at 34% of the screen height, except the Home hero, which is as tall as its text needs (D-231).
- Card scenes shrink to 76 dp; two-column grids stay two columns but tiles drop text to `small`.
- Sticky bottom actions (Submit, Save) stay visible above the keyboard (`imePadding`) and above the tab bar.
- Nothing important below a fold that cannot scroll: every screen scrolls.
- No horizontal text truncation for primary labels; allow two lines.

Edge-to-edge: draw behind system bars on all API levels (`enableEdgeToEdge()`), pad content with `WindowInsets.safeDrawing`. Status bar icons are always light.

## 9. Accessibility

- Contrast: `text` and `text2` on `bg`/`card` pass 4.5:1; `text3` only for 12 sp+ non-essential text.
- Every icon-only button has a `contentDescription` from string resources.
- Selected state is never shown by colour alone (radio dot, check mark, bold label).
- Focus order follows reading order; custom controls use `Modifier.semantics { role = ... }`.
- TalkBack pass on the main flows in M22.

## 10. Where the mockups simplify

The mockups are HTML at 390 × 844. When building:
- Use the token values above, not pixel values measured from a mockup screenshot.
- Mockup text is placeholder copy; final strings come from `strings.xml` in English and German (`08-i18n.md`).
- Images marked "IMG" in the mockups are placeholders for the twelve images in `art/README.md`.
- The mockup settings screen shows an "EN | TR" language toggle: build it as **English | Deutsch** (plus "System default").
