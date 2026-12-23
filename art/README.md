# Art

- `source/`: images reused from the old app (already final).
- `generated/`: empty on purpose. Every picture is drawn in code (`SceneArt`, `ArtBackground`), and that is final (Burak, 2026-12-23, D-262). The prompts below stay as a record in case an image is wanted one day; **nothing waits for them**.

The app never loads these PNGs directly. Claude Code converts them to WebP (quality 85–90, resized to at most 2× their largest display size) into `core/designsystem/src/main/res/drawable-nodpi/` with the resource names below. The PNG sources stay here.

## Reused (in `source/`)

| File | Resource | Used on |
|---|---|---|
| `home-hero-bg.png` | `art_hero_bg` | Home hero, Welcome, widget background |
| `flove-app-icon.png` | launcher icon source (adaptive icon foreground + monochrome derived in M00/M19) | App icon |
| `notification-heart.png` | reference for `ic_notification` (rebuilt as a white vector, notification icons must be single-colour) | Status bar |

## Style for every generated image

Use this sentence at the start of each prompt so they all match:

> Glossy 3D illustration, soft rounded shapes with a glowing neon outline, mostly violet (#8B5CF6) with rose (#E8457A) and peach (#FFB38A) accents, soft inner light, dark-theme friendly, transparent background, centred with padding, no text, no letters, no logos.

Export transparent PNG, square, at least 1024 × 1024. Faces only on the cute heart characters, nowhere else.

## Icons

None to generate. The crown is drawn (`Scene.Crown`); the map pins are drawn too (`Scene.Pins`); M20 only places them on the location consent screen and the empty Places list.

## Home and Us card backgrounds (optional)

The cards draw their own light and a small scene, so nothing is missing without these. An image replaces the scene and gets a dark scrim on the left. Same style sentence and export as the Explore backgrounds below. Landscape **1536 × 768 (2:1)**, subject in the **right third**, the **left two thirds stay dark**: the title, the text and the buttons sit there.

| File in `generated/` | Card | Accent | Subject |
|---|---|---|---|
| `bg-home-today.png` | Home, Today's questions | violet `#8B5CF6` | Two floating question cards with a heart on the front one. |
| `bg-home-feeling.png` | Home, your partner's feeling | amber `#FBBF24` | A small glowing cloud with warm light breaking through it. |
| `bg-home-tonight.png` | Home, Tonight's ritual | indigo `#818CF8` | A crescent moon with a small heart hanging from it on a thread, a few stars. |
| `bg-home-thinking.png` | Home, Thinking of you | rose `#E8457A` | Soft rings of light going out from a small glowing heart. |
| `bg-home-next-together.png` | Home, Next time together | cyan `#22D3EE` | A small glowing desk calendar with a heart on one day. |
| `bg-us-streak.png` | Us, the shared streak | peach `#FF9A76` | A heart-shaped flame with a few sparks. |
| `bg-us-jar.png` | Us, Appreciation jar | pink `#F472B6` | A glass jar full of small glowing paper hearts. |

## Explore and games backgrounds (M14 to M16)

Explore and its games use **background images that text sits on** (`docs/design/13-explore-games.md` §12): the game type cards, the type page and round intro headers, deck cards, and the Explore cards. They are a different kind of image from the transparent icons above: full-bleed, opaque, with a calm dark area for the text. Each one is optional at any time: until its file exists the app draws a code-made placeholder of the same size (the type colour as soft gradients plus the animated type mark), so no milestone waits for images. Add them whenever you like; the next Explore PR, or any PR you ask, converts them.

**Style sentence for every background** (put it at the start of each prompt):

> Glossy 3D illustration in a dark night-sky scene, soft rounded shapes with a glowing neon outline, mostly violet (#8B5CF6) and rose (#E8457A) light with one accent colour named below, soft inner light, deep near-black background (#0F0D16) with a gentle vignette, no text, no letters, no logos, no faces. Keep the subject in the area named below and leave the rest calm, dark and empty, because text will be placed there.

**Export:** PNG or high-quality JPG, opaque (no transparency), the size given. Claude Code converts them to WebP (q85) into `core/designsystem/src/main/res/drawable-nodpi/` as `art_bg_<key>` (dashes become underscores), cropped and scaled to the sizes the screens use (`tools/art/convert.py`; the first Explore PR that needs it creates the script, M19 extends it for the rest). The app always adds a dark gradient under the text, so images don't need to be very dark everywhere.

### Game types (7, one image each, used on the type card, the type page header and the round intro)

Square **1536 × 1536**. Subject in the **top half, centred**; the **bottom half** stays dark and quiet (the card's name and line sit there; the intro crops a wide strip from the top).

| File in `generated/` | Accent | Subject (after the style sentence) |
|---|---|---|
| `bg-type-know-me.png` | lavender `#A78BFA` | Two glowing heart-shaped puzzle pieces floating toward each other, small sparkles between them. |
| `bg-type-this-or-that.png` | amber `#FBBF24` | A soft fork in a glowing path splitting into two directions, one sunrise-warm, one moon-cool, two small floating signposts with blank boards. |
| `bg-type-most-likely.png` | pink `#F472B6` | Two cute rounded pointing hands (no faces) pointing playfully at each other, a burst of tiny confetti stars. |
| `bg-type-deep-talk.png` | rose `#E8457A` | A glowing ladder of three softly lit rungs rising into a starry sky, each rung a little brighter than the one below. |
| `bg-type-same-page.png` | cyan `#22D3EE` | A glowing open map with a dotted path and two small map pins meeting on the same spot. |
| `bg-type-wish-list.png` | mint `#34D399` | Three glowing paper lanterns or wish stars rising together, a few tiny hearts drifting up with them. |
| `bg-type-grow-together.png` | peach `#FF9A76` | A small glowing sprout with two heart-shaped leaves growing from a soft round pot, warm light around it. |

### Decks (14 at launch, one image each, used on deck cards; a deck without its own image uses its type's image)

Landscape **1536 × 1024**. Subject on the **right third**; the left two thirds stay dark (deck title, description and seen bar sit there). Each deck's accent is its type's accent.

| File in `generated/` | Deck | Subject |
|---|---|---|
| `bg-deck-little-things.png` | Little Things (Know Me) | A cosy coffee cup, a tiny houseplant and a pair of soft slippers, glowing. |
| `bg-deck-inner-weather.png` | Inner Weather (Know Me) | A small glowing cloud with a sun peeking out and a tiny rainbow. |
| `bg-deck-tiny-debates.png` | Tiny Debates (This or That) | A sun and a moon on a little see-saw, perfectly balanced. |
| `bg-deck-wyr-us.png` | Would You Rather: Us (This or That) | A tiny house by the sea and a tiny city loft floating side by side like islands. |
| `bg-deck-sweet-and-silly.png` | Sweet and Silly (Who's More Likely) | A small potted plant wearing a party hat next to a tiny disco ball. |
| `bg-deck-us-in-the-wild.png` | Us in the Wild (Who's More Likely) | A small glowing suitcase with travel stickers (no text) and a paper plane. |
| `bg-deck-warm-up-to-real.png` | Warm-up to Real (Deep Talk) | A softly glowing campfire with two mugs beside it. |
| `bg-deck-after-midnight.png` | After Midnight (Deep Talk) | A crescent moon over a quiet window with a candle, stars outside. |
| `bg-deck-map-future.png` | Map of Our Future (Same Page) | A glowing compass resting on a folded map, a tiny house shape on the horizon. |
| `bg-deck-what-we-value.png` | What We Value (Same Page) | A small glowing treasure chest, slightly open, light and small hearts inside. |
| `bg-deck-closer-with-care.png` | Closer, With Care (Wish List) | Two hands almost touching with a soft glow between them, a few tiny hearts. |
| `bg-deck-little-adventures.png` | Little Adventures (Wish List) | A hot-air balloon with a heart-shaped balloon drifting over soft hills. |
| `bg-deck-how-are-we-doing.png` | How Are We Doing (Grow Together) | A small glowing garden bed with five different little flowers. |
| `bg-deck-repair-kit.png` | Repair Kit (Grow Together) | A heart with a soft bandage and a tiny glowing toolbox beside it. |

New decks added later can get their own image with the same rules; until then they use their type's image.

### Explore cards (7)

| File in `generated/` | Size | Safe area for the subject | Used on | Accent and subject |
|---|---|---|---|---|
| `bg-explore-move.png` | 1536 × 832 (wide) | right 40 % | Your move hero card (M14) | rose: a glowing deck of cards fanned out with one card flipping, sparkles. |
| `bg-explore-story.png` | 1536 × 832 | right 40 % | Your story so far and What we've learned header (M14, M15) | violet: a glowing constellation shaped like a heart, connected stars. |
| `bg-checkin.png` | 1536 × 832 | right 40 % | Weekly check-in card and screen header (M16) | mint: two overlapping speech bubbles, rose and violet, a small heart between them. |
| `bg-cup.png` | 1024 × 1024 | top half | What fills your cup tile and header (M16) | rose: a glowing cup filling with warm light and tiny hearts. |
| `bg-date-ideas.png` | 1024 × 1024 | top half | Date ideas tile and header (M16) | amber: a small picnic blanket with a basket under string lights. |
| `bg-bucket-list.png` | 1024 × 1024 | top half | Bucket list tile and header (M16) | mint: a glowing checklist scroll with a tiny star on top (no text). |
| `bg-repair.png` | 1024 × 1024 | top half | Repair guide tile and header (M16) | indigo `#818CF8`: a lifebuoy-shaped heart floating on calm water. |

Count: 7 type + 14 deck + 7 Explore = 28 images. The 7 type images and `bg-explore-move` make the biggest difference; start with those if you only make some.

## Rules

- Images decorate; they never carry meaning alone. Every image has a text label nearby or `contentDescription = null` when purely decorative.
- Use images sparingly: at most one large image per screen. Explore is the exception: its cards carry background images by design, each kept quiet with a scrim under the text. On small screens (< 700 dp tall) follow the size rules in `docs/design/03-design-system.md` §8; art rules are in §7.
- Keep total drawable size under 3 MB.
