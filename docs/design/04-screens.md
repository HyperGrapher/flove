# Screens

Every screen has: a route (`NavKey` in `core/model/nav`), a mockup, the milestone that builds it, its content, its states, and its data source. "Partner" below means the partner's display name, inserted from the profile (mockups use "Deniz").

Every screen must handle these states unless it says otherwise: **loading** (skeleton shapes, not a spinner, after 300 ms), **content**, **empty** (`EmptyState` with art), **error** (inline message + Retry; cached content stays visible with a small "Offline" pill), and **not paired** (only reachable states before pairing are auth, onboarding and pairing).

## 1. Navigation map

```
Splash (system splash API, no custom screen)
 ├─ not signed in ───────────────► Welcome ─► EmailSignIn / EmailSignUp ─► VerifyCode
 │                                           └► ForgotPassword ─► VerifyCode ─► NewPassword
 ├─ signed in, onboarding_step < 4 ► Onboarding (Name ─► Photo ─► Start date ─► Pair)
 ├─ signed in, no active couple ──► Pairing
 └─ signed in and paired ─────────► MainShell (floating tab bar)
                                     ├─ Home ─► Questions ─► Reveal(questionId) ─► Thread
                                     │       ├► Tonight
                                     │       └► (cards deep-link into other tabs)
                                     ├─ Explore ─► GameType(type) ─► Round(roundId) (intro, play, waiting, reveal, results),
                                     │             GameHistory ─► PastRound(roundId), Learned,
                                     │             CheckIn, DateIdeas, Cup, BucketList, RepairGuide
                                     ├─ Feed ─► (each row opens its subject)
                                     ├─ Memories ─► Memory(id) ─► MemoryEditor
                                     └─ Us ─► Letters ─► Letter(id) / WriteLetter
                                             ├► Calendar ─► Event(id) / EventEditor
                                             ├► Jar (appreciations)
                                             ├► Location ─► Map ─► PlaceEditor
                                             ├► Our songs ─► Song(id) (M21A), also from Home
                                             ├► Premium (paywall)
                                             └► Settings ─► Profile, Notifications, DayStart,
                                                           Language, Account (unpair, delete, export),
                                                           DevTools (testers only)
```

- Navigation 3 with one back stack per tab (switching tabs keeps each tab's stack; tapping the active tab pops to its root).
- Detail screens push over the shell and **hide the tab bar**.
- Deep links (`flove://open/{type}/{id}`) build the back stack as: tab root, then the subject screen, so Back lands somewhere sensible.
- `flove://invite/{code}` opens Pairing with the code prefilled (or stores it until sign-in and onboarding finish).

## 2. Start

### Welcome — `01-welcome.html` — M03

- Full-bleed `home-hero-bg` with a `night` gradient scrim from 40% down, app icon (72 dp) with rose glow, lowercase wordmark "flove".
- One swipeable line of copy (3 slides, pager dots) above fixed buttons: **Continue with Google** (`Light`), **Continue with email** (`Tonal`), small terms/privacy line.
- Signing out returns here without the pager auto-advancing.
- Small screen: hero image fills the top 45%, buttons stay pinned.

### Email sign in / sign up / verify / reset — M03

Not in the mockups; build them from the same parts: `FloveTopBar` with back, `title`, `FloveTextField`s, one `Primary` button at the bottom (above the keyboard).
- Sign up: email, password (min 8, show/hide), then **VerifyCode** (6-digit `OtpField`, "Resend in 0:45" timer, "Wrong email?" back link).
- Sign in: email, password, "Forgot password?". Unverified accounts go to VerifyCode.
- Reset: email → VerifyCode (recovery code) → NewPassword.
- Errors mapped to friendly strings: wrong password, unknown email (same message as wrong password, to avoid account discovery), rate limited, no network.

### Onboarding — `02-onboarding.html` — M04

Four steps, gradient `ProgressBar` at top, one `Primary` "Continue" at the bottom in the same place each step, Back in the top bar. Progress saved per step to `profiles.onboarding_step`, so reopening resumes.
1. **Name**: display name (1–30 chars).
2. **Photo**: pick from gallery (Photo Picker, no storage permission) or skip; circular crop preview; upload in the background.
3. **Start date**: "When did you get together?" date picker; answers back "412 days together". Optional, can skip. Stored on the couple at pairing (kept on the profile until then).
4. **Pair**: hands off to the Pairing screen content with the two-linked-hearts art (placeholder until generated).

### Pairing — `03-pairing.html` — M04

- Top: "Your code" in six big letter tiles (alphabet without 0 O 1 I L), copy button, **Send invite link** (`Primary`, share sheet with `flove://invite/{code}` plus a short text), expiry "Valid for 23 h".
- Below: "Have their code?" six-tile input → `preview_invite` → confirm sheet "Pair with Deniz?" with avatar and name → `accept_invite`.
- Realtime: when the partner accepts my code, this screen moves to Home by itself (listen on `couple_members` for my user id, plus a 10 s poll fallback while on screen).
- Reassurance line: "You can unpair any time in Settings."
- Errors: expired, already used, own code, already paired, too many attempts.

## 3. Daily loop

### Home — `04-home.html` — M05 (Today card), M09 (mood + tonight), M10 (streak), M13 (countdown), M11 (on this day)

Top to bottom:
1. **Hero** (`HomeHero`, D-231): `home-hero-bg` to the edges and under the status bar with a scrim. A greeting that follows the hour; both avatars joined by a line of light, with the feeling each shares as a badge; a mint ring and "Deniz is here" while the partner has Flove open; the days together as the big number (without a start date the streak, without a streak both names); the streak pill (opens Us); one next step. The heart between the avatars sends a nudge (M09). The parts rise in one after the other, once per visit of the app (not on every return to Home); on scroll the art moves slower than the page.
   The next step: my open questions, then (from 18:00 until the couple's day starts) rating the day, then the answers to read (until I have opened them; then nothing), then "Send an appreciation" while the partner still answers. Without a start date the streak number opens Us. It only picks among what the page offers anyway.
2. **Daily questions card** (`LakeCard`): "Today's questions", a headline that follows the state, the deck of today's cards at the right, both faces with one arc per question, and one button: "Start" / "Continue" / "See answers" / "Waiting for Deniz".
3. **Partner feeling**, then **Tonight**, one card per row.
4. **Thinking of you** row: one-tap nudge.
5. **On this day** memory (M11), shown only when one exists.
6. **Our map** (M20, D-336): opens the map once both said yes (Back leads to the Location page), else the Location page; it says how far apart we are when both spots are from today.
7. **Today's song** (M21A): stands between Tonight and Thinking of you; both picks as full rows, reactions, or "Pick a song" (`14-music.md` §5.2). **Song of the moment** right below it: the partner's latest, mine in one line, "Add current Spotify song" (§5.2.1); from M21F also what the partner is listening to.
8. **Coming up** (M13, D-208), after the feeling and Tonight cards: the next time together as the main card with its countdown; birthdays and the anniversary within three months in their own warm cards; then the next three events (date, title, time, who). Each opens its occurrence, the header opens the calendar. With nothing ahead, one card opens the editor.

Before a feature's milestone lands, its card is simply absent (not a placeholder). The top bar shows the couple day ("Today · resets at 00:00").

### Questions — `05-questions.html` — M05

- Top bar with "Day changes at {time}" and the history button. No progress ring: the counts are in the hero.
- Hero (`LakeCard`): the deck between both faces with their arcs, a headline that follows the state and one line of help.
- Four question cards. Each has a kind tone: Guess violet, Pick one rose, Yes/No blue (`sky`), Write pink-violet (`#E879F9`). States: **open** (inline: `AnswerOption`s with the letters A, B, C, two large Yes and No tiles, or a text area; Submit), **answered and waiting** (dimmed, "Waiting for Deniz", lock), **revealed** ("See answers" → Reveal).
- Only one card is expanded at a time; answering collapses it and opens the next unanswered one.
- Guess questions show "What would Deniz pick?" framing.
- Data: `get_today_set()` RPC result cached in Room; answers via `submit_answer`.

### Reveal — `06-reveal.html` — M05

- Header "You matched" (mint) or "Now you know" (violet).
- Two answer cards: mine with a violet left edge, partner's with a rose left edge, each with avatar and name. Flip-in animation; match celebration (heart burst) once per question.
- Thread below as chat bubbles (mine `love` gradient, partner `card2`), input at the bottom. Read state written on open. The page opens at the verdict and the answers; only a message that arrives later, or one I send, scrolls to the end.
- Quick actions: "Make it a date" (opens EventEditor prefilled, M13) and "Save as memory" (MemoryEditor prefilled, M11). Hidden until those milestones exist.

### Share your feeling — Home card and sheet — M09 (review 2026-12-19)

- Home partner card: "Deniz is feeling tired" with the amber mood icon and "since 14:20", or "Deniz hasn't shared a feeling yet". Buttons **Share mine** (violet) and **Ask how they are** (tonal; asks the partner to share, once an hour; it is not the nudge).
- Feeling sheet: "How are you feeling?", my current feeling with "until 03:00" and **Stop sharing**, the 12-mood `MoodGrid`. One tap shares and closes the sheet; a toast says the partner can see it.
- Expiry: 12 hours, or the start of the next couple day, whichever comes first. The feed keeps every share as history.

### Tonight — `07-tonight.html` — M09

- Night palette: `night` gradient background, indigo (`#818CF8`) accents.
- No mood step: Tonight has two steps, Rate the day and One line about today. Feelings are shared from Home (below).
- Day rating: `HeartRating` with a word under it (1 "Rough day", 2 "Meh", 3 "Okay", 4 "Good day", 5 "Great day").
- One line: "One thing about today" (optional, max 280).
- Partner's rating card: blurred and locked until I rate (same reveal rule; on API < 31 the "blur" is a scrim with a lock and no visible values).
- Moon-with-heart art (placeholder until generated). One `Violet` button "Save tonight".

### Feed — `08-feed.html` — M08

Full spec in `05-feed.md`.

## 4. Together

### Explore and games — `explore-games/` — M14, M15, M16

Everything about the Explore tab, the game type page, rounds (intro, play, waiting, reveal, results), history, past rounds, What we've learned and the Explore extras is specified in `13-explore-games.md`, with the mockups in `docs/mockups/explore-games/` (`explore.html`, `type.html`, `play-*.html`, `history.html`, `past-game.html`, `learned.html`, `m16-*.html`). The older `09-explore.html` and `10-game.html` are replaced.

### Memories — `11-memories.html` — M11

- "On this day" big photo card on top when one exists.
- `SegmentedControl`: Timeline / Grid / Places (M20). Places puts the memories that have a spot on the map as small photos; close ones share a pin with a number, and a tap brings up their cards. The editor has "On the map" to pick the spot.
- Timeline grouped by month with sticky month headers. Each item: cover photo, title, date, whose sides are written; a missing side for me shows a rose "Add yours".
- Add button: 56 dp `love` gradient rounded square floating above the tab bar on the right.
- Empty state: polaroid-stack art.

### Memory detail — `12-memory.html` — M11

Full-bleed cover with extra photos as thumbnails over it (tap to view full screen with swipe), title, date, place name (text only unless location exists). Two sides: mine (violet left edge), partner's (rose left edge). An empty side is a dashed card with one `Soft` button ("Write your side" / "Ask Deniz" which sends a nudge). Edit and delete in the top bar menu (author only).

**MemoryEditor**: title, date, up to 10 photos (30 premium) via Photo Picker, my side text (max 2000), optional place name. Uploads run in WorkManager with a progress row; the memory is created first and photos attach as they finish.

## 5. Us

### Us — `14-us.html` — M10

- Couple header: both avatars, names, "Together since 3 March 2024".
- Shared streak card in the `warm` gradient: count, this week's 7 days (done, frozen in `sky`, missed), "1 freeze left this week".
- Stats you did together (answers revealed, memories, letters, dates).
- Tiles: Letters (M12), Calendar (M13), Jar (M09 data, screen M10), Location (M20, with Premium tag and consent status), Premium, Settings; above them the wide card Our songs (M21A). Tiles for features not built yet are absent.

### Letters — `13-letters.html` — M12

- Peach world: letter cards use `peach` accents. Openable letters glow and float; locked ones show "Opens in 3 days" or "Opens when Deniz feels sad".
- Copy explains: "Flove keeps the text sealed on the server until it's time."
- "Write a letter" opens a sheet with "Open when…" moments (a date, "you feel sad", "you miss me", "you can't sleep", "our anniversary") → WriteLetter (title, body max 5000, optional photo premium) → Seal.
- Letter view: open animation (envelope art), body, photo, reply via thread.

### Calendar — `15-calendar.html` — M13
- Past events (ended, or started when they have no end) are dimmed (D-209).

- "Next time together" countdown card at the top (from events flagged `together`).
- Month grid with type-coloured dots (cyan events, pink-violet memories, amber birthdays, rose anniversaries).
- Day list below: event rows with time, title, attendee avatars.
- EventEditor: title, date, all-day or time (Material 3 date and time pickers), "We'll be together" toggle, who's in it (me, partner, both), reminder (none, at time, 1 h, 1 day), note.
- Birthdays (from profiles) and the anniversary (from `together_since`) appear automatically and cannot be deleted, only hidden.

### Jar — M10

Appreciations as a jar: a grid of folded notes, newest first, heart button on each. "Add a note" sheet (max 280). Free limit shown when reached. Jar art (placeholder until generated).

### Location — `16-location.html`, Map — `17-map.html` — M20

Full spec in `06-location.md`.

- **Location:** two pins that lean into a heart, the headline for the state, `ConsentFaces` (the lock opens when both said yes), then what matters in that state: remind, pause, how you share, places, the promise, "Stop sharing". The main action stays at the bottom. Without Premium the same page explains it and leads to the paywall.
- **Map:** the map is the screen; a pill on top says who shares, the panel at the bottom has the partner, three numbers (apart, updated, battery) and On my way, Nudge, Pause. A dotted trail joins the two pins, a moving pin glides, a trip ripples.
- **Place editor:** the pin stands still, the map moves under it, the circle grows with the slider. Picture, name (the street is offered), size, whose arrivals.
- **Us tile:** says who shares; with a crown while there is no Premium.

### Music — `music/` — M21A to M21G

Share sheet, Our songs, the song's page, search, songs on moments, Settings → Music, playing, the guessing games, Listening now and Listen together are specified in `14-music.md`, with the mockups in `docs/mockups/music/`. The soundtrack row in `08-feed.html` is replaced.

### Premium — `18-premium.html` — M06 (screen), M24 (purchase)

- Crown art, "Flove Premium for both of you".
- Green "Free forever" box first (questions, tonight, moods, memories, streak).
- Premium list (question packs and history, all games, unlimited letters with photos, 30 photos per memory, location and places, widget styles, unlimited appreciations).
- Plans: monthly and yearly cards with a 7-day trial note. **Until M24** the buttons are replaced by "Coming soon" text, and testers see "Turn on test premium" which opens DevTools. Prices shown in M24 come from Play (`ProductDetails`), never hard-coded.
- If premium is active: "Premium is on for both of you" with source ("Test" or "Google Play") and renewal date.

### Settings — `19-settings.html` — M17

`feature/settings`. The page starts with a card about me (edit: photo, name, birthday, email shown) and the Premium row, then:
- **Us**: together since, our day starts (with time zone), hidden calendar events. The first two open "The two of us": a 24-hour dial with a heart at the day start, a time from noon on is refused with a line saying why (D-285), "Counts from …" while a change waits, and "Use <city>" when this phone is in another time zone.
- **App**: notifications (per-type switches with type colours, quiet hours, ritual reminder time), widgets (each widget on a wallpaper, "Add to home screen", and the style of every placed one, D-310) and the language (Phone / English / Deutsch, applied at once).
- **Your data and account**: export (prepare, then save or share), sign out (asks first), unpair (type the partner's name, offers the export first), delete account (what goes, sign in again, last question; then a goodbye page).
- **About**: privacy policy and terms (placeholder until M23), open-source licences, version. **Developer** (testers, in builds with the dev tools) opens DevTools; it is the only way in, also without the server (D-340).

Without a partner, Settings opens from the gear on the Pairing screen or on set-up's Pair step (D-340), without the Us group, Premium and unpair. Location sharing joins with M20.

### DevTools — M06 (premium switch), grows over time

Testers only; the entry does not exist for other users. Contents: test premium on/off for my couple (calls `set_test_premium(bool)`, server checks `is_tester`), component gallery, app info (build, Supabase URL host, FCM token present yes/no), "Send me a test push", recent logs (copy), "Show onboarding again" (local only). No data wipes.

## 6. Widgets — `20-widgets.html` — M18

Module `widget`. Four Glance widgets, each resizable; the face is drawn by `WidgetInk` (D-305) in the exact size the launcher gives.

| Widget | Size | Shows | Tap |
|---|---|---|---|
| Days together | 2 × 2 | The number of days, since when, both faces | Us |
| Next time together | 2 × 2 | Days left, "Tomorrow" or "Today" with the time (D-307), the date cards | The event, or the calendar when nothing is planned |
| Partner's feeling | 4 × 1 | The feeling and since when; a heart that arrived later comes first | Home; the heart sends a nudge |
| Today's questions | 4 × 1 | "Deniz is waiting for you" (D-309), questions left, or all open, with the hand of cards | Questions |

- **The heart:** On its way, then for four seconds "Deniz will feel this", or why not (too soon, 20 a day, no connection).
- **Styles:** love gradient (free), glass (surface at 60 % with a border; launchers can't blur) and warm (premium). Chosen per widget on the style page with a live preview (D-311).
- **Signed out / no partner:** every widget invites to open the app.
- **Corners:** the launcher's own on Android 12 and later, 26 dp drawn before that.
- **Motion:** once per look, no loops (D-306).

Widget data comes from Room (`WidgetDataRepository`); refresh rules in `09-notifications.md` §7.

## 7. Small-screen checklist (every screen)

- Renders without clipping at 360 × 640 dp and 1.3× font scale (screenshot test `small` config).
- Primary action reachable without scrolling past the keyboard.
- Two half-width cards stack under 380 dp.
- Long German labels wrap, never truncate mid-word on primary actions.
