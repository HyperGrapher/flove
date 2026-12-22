# Design polish: everything outside Explore

Branch `design-polish`, one PR. A visual pass that brings Home, Memories, Us and the shared chrome up to the level Explore and its games set (M14, M15). Behaviour, data, navigation and business logic stay the same. Explore and its sub pages stay as they are; the only change there is the removal of the old `card-asset` images.

Status: ☐ open · ◐ in progress · ☑ done

## 1. What Explore does that the rest doesn't

| Piece | Where it lives today | What happens to it |
|---|---|---|
| Light on a card: an elliptical glow from one corner plus a faint one opposite (`Glow`, `glowSurface`, `tintedCard`) | `games/Glows.kt`, internal | Moves to `core/designsystem/Glows.kt`; `FloveCard` uses it |
| Card backgrounds that take an image later and draw light and stars until then (`ArtBackground`) | `games/` | Used as it is by the Home, Memories and Us heroes |
| Card corners 22 dp, big cards 24 dp, heroes 28 dp | one-off numbers | `FloveRadii.card`, `cardLarge`, `x2l` |
| Text tints on dark light (`amberText`, `peachText`, `pinkText`), the hero base colour | `GameColors` | `FloveColors`; `GameColors` points to them |
| Entrance: rise 24 dp with a small overshoot, 550 ms, 60 ms apart (`cardIn`) | `games/ExploreCards.kt`, `GameMotion` | `FloveMotion.CARD_IN`, `CARD_STAGGER`, `spring`; `cardIn` moves to `Entrance.kt` |
| Numbers that count up, bars that fill once (1200 ms, ease out) | `GameMotion.COUNT`, `BAR` | `FloveMotion.COUNT`, `BAR` |
| Loops that stop off screen and with animations off (`rememberLoop`, `onVisible`) | `games/Loops.kt` | Moves up to `core/designsystem` |
| A small drawn, moving mark per type (`TypeMark`) | `games/` | Same idea for the rest of the app: `SceneArt` |
| A coloured edge that says what a row is about | `RoundRow` | `FloveCard(edge = …)` |
| Press: 0.97, no ripple (`cardClick`) | `games/ExploreCards.kt` | `FloveCard` already does this |

New shared piece: **`SceneArt`**, small scenes drawn on a Canvas (question cards, moon, jar, envelopes, photo stack, calendar, linked hearts, flame, bell, bubbles, cloud). They replace the old card art and every dashed "IMG" box, move gently while on screen and stand still with animations off.

## 2. Screens

### Home
| Part | Now | Drift | Change | |
|---|---|---|---|---|
| Hero | Avatars on flat black, names, two text lines, a pill | The mockup has the lake art, "Day 412" as the headline and pills. None of that is there | Full-bleed `home-hero-bg` with a scrim; greeting by time of day; avatars with presence, joined by a line of light and the heart; days together as the big number that counts up; streak and feeling pills; one next action. Calm entrance, slow parallax on scroll. Falls back to the streak, then the names, when there is no start date | ☑ |
| Today's questions | Grey card, two rows of dots, old 3D art | Mockup: violet card, eyebrow, avatars beside their dots | Violet light, faces with four segments each, drawn question cards | ☑ |
| Share your feeling | Heading squeezed into four lines, both buttons break in two lines | Mockup keeps it short | Amber light from the mood, its icon large, one card per row so the buttons fit | ☑ |
| Tonight's ritual | Flat indigo card | Mockup shows it as a night card | Night light, drawn moon, status | ☑ |
| Thinking of you, appreciation | Grey card | | Rose light, rings that go out from the heart, today's count as a pill | ☑ |
| Coming up | Two styles, grey list | | Calendar light and a countdown tile; warm and rose occasions; date leaves in the list | ☑ |
| On this day | Fine with a photo, empty without | | Photo stack when there is no photo | ☑ |
| Notification prompt | Double padding, grey | | Bell scene, violet light, normal padding | ☑ |
| Last line "Your streak and more will live here." | Outdated: the streak is on the page | | Removed | ☑ |

### Memories
| Part | Now | Change | |
|---|---|---|---|
| Timeline cards | Grey, 92 dp photo, one line of status; no timeline | A rail with a dot per memory, photo with depth and count, coloured light (rose when my side is missing) | ☑ |
| Month headers | Plain row | Month chip on the rail | ☑ |
| Grid | Grey caption | Same corners, caption with title and count | ☑ |
| Empty | Dashed "IMG" | Photo stack scene | ☑ |
| Detail, editor | Two sides in grey | Light in each person's colour | ☑ |

### Us
| Part | Now | Change | |
|---|---|---|---|
| Hero | Glow is cut off by a hard edge at the top and bottom | Glow fades out, runs under the status bar; avatars joined | ☑ |
| Streak card | Close to the mockup | Warm light, bigger number, flame that moves | ☑ |
| Our space | Five grey tiles of different heights with a gap | Tiles lit in their own colour, equal height | ☑ |
| Appreciation jar | Icon in a grey card | Jar scene that fills with the number of notes | ☑ |
| Together so far | Number left, caption centred | Centred, counts up | ☑ |
| Jar page | Grey notes | Notes with light in the writer's colour, the jar on top. No tilt: the text reads better straight | ☑ |
| Open when letters | Mail icon tiles | Drawn envelopes: sealed, ready (moves), open | ☑ |
| Settings (notifications) | One long unlabelled grey list | Grouped under headings with icons in the colour of each kind | ☑ |

### Anywhere else
| Part | Now | Change | |
|---|---|---|---|
| Tab bar | The selected pill jumps | The pill opens from the middle and lights up, the icon grows a little; same size | ☑ |
| Bottom sheets | Flat | Optional light at the top edge in the sheet's colour (Explore's sheets keep theirs) | ☑ |
| Toasts | Grey box | Light in the page's colour | ☑ |
| Empty and error states (feed, letters, questions, start-up) | Small icon tile, a settings cog for "Can't reach Flove" | Scenes: bubbles, envelope, question cards, cloud | ☑ |
| Loading | Grey pulsing boxes | Kept: the boxes already have the shape of what comes | – |
| Tonight, Pairing | Dashed "IMG" boxes | Moon, linked hearts | ☑ |
| Overflow menu on Home | Stock menu, square | App corners and border | ☑ |
| Feed rows, calendar, premium, questions | Use `FloveCard` | Get the new card surface; no layout change | ☑ |

## 3. Old card images

`card-asset-1..3` (app, mockups) and `home-game-card-asset-1..3` (`art/source`) are deleted with every reference. Explore's three decks that used them show the type's own mark in the same place.

## 4. Logic changes, asked and answered

1. **Live presence on Home.** Approved by Burak on 2026-12-22 and built (D-231). Home joins the couple's channel, so the partner also sees that I am here. Explore's "Play live" ignores it.

## 5. Checks

Every changed screen: 411 dp English and 360 dp German; the Home hero also at 1.3× and 1.6× font size and with system bars. Nothing under the tab bar, the keyboard or the navigation bar.
