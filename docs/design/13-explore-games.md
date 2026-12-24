# Explore and games

How the Explore tab and its games work, screen by screen and rule by rule. Built in **M14** (engine, Explore, four game types, history), **M15** (three more game types, What we've learned, full history) and **M16** (the rest of Explore: check-in, date ideas, What fills your cup, bucket list, repair guide).

**Mockups:** `docs/mockups/explore-games/` (open `index.html`). They are the visual target for every screen named here: layout, colours, type marks, motion and copy. `principles.html` in that folder is the visual reference (glossary, motion specs, words table, components). Where this file and a mockup disagree, this file wins; where this file is silent, follow the mockup. The older `09-explore.html` and `10-game.html` are replaced.

**Background:** the research behind every rule is in Burak's games research report (Dec 22, 2026). The seven product decisions taken from it are `D-G01` to `D-G07` in `docs/progress/decisions.md`.

**Visual quality comes first.** Explore and its games are the part of Flove people play with; they must look and move like the mockups from the first PR, not "functional now, pretty later". Build the shared components (§13) properly in `core:designsystem`, with their animations, before the screens that use them. Existing cards may be changed, or new ones added, when Explore needs it (add them to the gallery).

---

## 1. Terms

From biggest to smallest: a **game type** holds **decks**; a **round** draws **prompts** from one deck.

| Term | Meaning |
|---|---|
| **Game type** | How a game plays: its mechanic, colour, animated mark, moods, prompt kinds and result rules. Seven, fixed in code (§4). |
| **Deck** | A themed set of prompts inside one type, free or premium. Two per type at launch. **No cap on prompts:** Burak and his girlfriend add prompts every week (later through an admin panel), and decks can be added too. |
| **Round** | One play session: 6 to 12 prompts drawn from one deck that the couple hasn't seen yet. Async or live. Saved after every answer; stored as a snapshot when both finish. |
| **Prompt** | One question. Has a kind, a depth, one main relationship area (and an optional second), a tone and flags (§3 of `12-content.md`). |
| **Depth** | 1 light, 2 personal, 3 deep. Set on each prompt, not on the deck. |
| **Comfort level** | Each partner's chosen maximum depth (Light, Personal, Deep). A round never goes deeper than the lower of the two. Neither sees the other's choice, only the shared level. |
| **Relationship area** | One of 13 areas (§3.2), tagged on every prompt. Powers "in sync by area", balance in draws, and later insights. |
| **Mood** | A filter chip on Explore (Laugh, Learn about each other, Talk deep, Dream and plan, Feel closer). Attached to game types. |
| **Prompt kind** | The answer input: `choice`, `scale`, `who`, `text`, `rank`, `consent`, `area_rating`. |
| **Role** | In Know Me, whether an answer is about yourself (`self`) or a guess about your partner (`guess`). Other types only use `self`. |
| **Reveal** | Showing both answers once both have answered. Per round (async) or per prompt (live, and always in Deep Talk). |
| **In sync** | A Know Me guess that matches, or lands one step away on a scale. Counted per guess: 8 prompts give 16 guesses. |
| **Now you know** | How a miss is shown: something new learned, never "wrong". |
| **Tiny debate** | Different picks in This or That. |
| **Shared yes** | A Wish List item (or date idea) both said Yes to. The only consent answers that are ever shown. |
| **Pass** | Skipping a prompt, no reason asked. The partner sees "passed" on that card only; it never counts against sync. |
| **Seen** | Prompts a couple already had in any round. They don't come back until the deck is used up. |
| **Snapshot** | An answered prompt points to the exact prompt revision that was shown, and the results are stored when both finish. Editing a prompt later never changes an old round. |
| **Experiment** | The one-week thing to try that comes out of Grow Together (M15). The weekly check-in asks if you tried it (M16). |

**Language:** decks, prompts, options and hints are English only, on every phone (D-G13; `12-content.md` §3.4). Everything else on these screens is app UI in English and German. German UI terms (keep them the same everywhere): Spielart (game type), Deck (deck), Runde (round), Frage (prompt), Komfortstufe (comfort level), Leicht / Persönlich / Tief, Passen (pass), Im Einklang (in sync), Jetzt weißt du's (now you know), Kleine Debatte (tiny debate), Gemeinsames Ja (shared yes), Experiment.

## 2. Twelve rules every game follows

If a screen breaks one of these, the screen changes, not the rule.

1. **Answer privately, reveal together.** Nothing of the partner's shows until you have answered that prompt yourself.
2. **Team results only.** "In sync on 11 of 16", "5 new things learned". No per-person scores, no "who knows whom better", no winner.
3. **Mismatches are discoveries.** A miss reads "Now you know", with a sparkle. Never "Wrong".
4. **Depth by mutual comfort.** Each picks Light, Personal or Deep; a round uses the lower. One tap to change.
5. **Pass is free.** A Pass on every prompt, no reason asked.
6. **Guess only on safe ground.** Know Me prompts are warm, practical or funny (`guess_safe`). Never doubts, dislikes or fears of loss.
7. **Affectionate traits.** Who's More Likely is silly or sweet. Nothing that shames.
8. **Every reveal invites a response:** a reaction, "Tell me more" (a thread on that card), and a short talk-about-it hint.
9. **Content rules stand:** no money amounts, sex, health conditions, exes by name or grievances (`12-content.md`).
10. **Fresh every time.** No prompt repeats for a couple until its deck is used up; games and daily questions never share prompts.
11. **Short rounds.** 3 to 10 minutes. Saved after every answer; a round can wait days for the partner.
12. **Kind nudges.** One automatic "Your turn" push when the partner finishes; at most one manual nudge per round per day.

## 3. Content model in short

Full format, tags and rules for writing prompts: `12-content.md` §3. Data: `02-backend.md` §4.10.

### 3.1 Tags on every prompt

| Tag | Values | Used for |
|---|---|---|
| `area` (+ optional `area2`) | the 13 areas below | balanced draws, "in sync by area", Learned's love map, later insights |
| `depth` | 1 light, 2 personal, 3 deep | comfort cap, Deep Talk rungs |
| `tone` | `playful`, `warm`, `reflective`, `growth` | mixing a round so it never gets heavy for long |
| `stage` | `new`, `long_distance`, `living_together`, `kids` (none = fits everyone) | weighting prompts to fit the couple |
| `guess_safe` | true / false | only true prompts can appear in Know Me |
| `sensitivity` | `normal`, `sensitive`, `consent` | `sensitive` needs both on Deep; `consent` uses mutual-only reveal |
| `measure` | `preference`, `perception`, `satisfaction`, `wish` | tells a later analyzer what an answer means |
| `ai` | true / false | false for Wish List and anything private; read only after both opt in (later) |

### 3.2 The 13 relationship areas

`love_map` (knowing each other's inner world), `fondness` (noticing and saying what you admire), `support` (turning toward, comfort, good news), `communication`, `conflict_repair`, `fun_play`, `novelty` (trying new things), `affection` (non-sexual), `trust` (being a team), `shared_dreams` (values, rituals, the life you build), `everyday_life` (home, time, money attitudes, never amounts), `family_friends`, `distance` (long distance, and room to be yourself).

Display names EN/DE are app strings (`game_area_<key>`).

## 4. The seven game types

| Key | Name (EN / DE) | Colour | Moods | Prompt kinds | Round | Reveal | Live | Launch decks (free / premium) | Milestone |
|---|---|---|---|---|---|---|---|---|---|
| `know_me` | Know Me / Kennst du mich? | `#A78BFA` | learn, laugh | `choice`, `scale` (5 hearts), each with self and guess text | 8 prompts (16 guesses) | round; prompt when live | yes | Little Things / Inner Weather | M14 |
| `this_or_that` | This or That / Dies oder das | `#FBBF24` | laugh | `choice` with exactly 2 options | 12 | round; prompt when live (5 s ring) | yes | Tiny Debates / Would You Rather: Us | M14 |
| `most_likely` | Who's More Likely / Wer eher? | `#F472B6` | laugh | `who` (Me · partner · Both of us) | 10 | round; prompt when live | yes | Sweet and Silly / Us in the Wild | M14 |
| `deep_talk` | Deep Talk Ladder / Tiefgang-Leiter | `#E8457A` | deep, learn | `text` (1–500) | 6 on up to 3 rungs | always per prompt | yes | Warm-up to Real / After Midnight | M14 |
| `same_page` | Same Page / Auf einer Linie | `#22D3EE` | plan | `scale` as a two-ended slider, `rank` (top 3 of 5–6) | 8 | round | no | Map of Our Future / What We Value | M15 |
| `wish_list` | Wish List / Wunschliste | `#34D399` | closer, plan | `consent` (Yes · Maybe · Not for me) | 12 | round, shared yeses only | no | Closer, With Care / Little Adventures | M15 |
| `grow_together` | Grow Together / Zusammen wachsen | `#FF9A76` | closer, deep | check-up decks: `area_rating` + focus + wish; talk decks: `choice`, `rank`, `text` | check-up: all area items of the deck (8–13); talk: 8 | round | no | How Are We Doing (free once a month) / Repair Kit | M15 |

- Type names, lines and moods are app strings (EN and DE); deck titles come from the database in English.
- Colours become design tokens (`FloveTheme.gameColors`), never literals in feature code. Each type also has an animated mark (§11) and a background image (§12).
- Moods: `laugh` Laugh / Lachen, `learn` Learn about each other / Mehr übereinander erfahren, `deep` Talk deep / Tief reden, `plan` Dream and plan / Träumen und planen, `closer` Feel closer / Näher fühlen.
- Round sizes live in `game_types` (min/max) so they can be tuned without an app release; the app shows the count the server drew.

### 4.1 Know Me (M14)

**Job:** update each other's love maps, with laughs. **Flow per prompt:** first "Answer for you" (the `self` text), then the card flips and asks "Guess Deniz" (the `guess` text, `{partner}` filled in). Both answers are needed before the next prompt; Pass skips both.

**Verdicts per guess:** exact match = in sync (heart burst); scale guess one step away = "So close" (counts as in sync); otherwise "Now you know" (discovery sparkle). A card shows both directions: what Deniz picked and your guess, what you picked and Deniz's guess. Card verdict: "In sync both ways", "In sync", "So close", or "Now you know".

**Results:** hero = shared ring "In sync on X of Y guesses" (Y = 2 × prompts both answered, passes excluded), sub-line "And N new things learned" (N = guesses not in sync). Then **Things you learned** (one card per miss: "Deniz would be the coffee machine", or "Deniz now knows your karaoke move"), **In sync by area** (bars per area across this couple's Know Me rounds so far, never per person), the reveal cards, and actions (Play again, Tell me more on any card).

### 4.2 This or That (M14)

**Job:** play and light preferences. Two options, one tap, 12 pairs. Live: a 5-second ring per pair; no pick in time counts as a pass.

**Reveal:** each pair flips to both picks: "Same pick" (small heart) or "Tiny debate" (both labels shown, amber). **Results:** ring "Same pick on X of Y", then **Your tiny debates** as a list framed as what makes you two you ("Sunrise vs sunset: a debate for your next trip"), then all pairs.

### 4.3 Who's More Likely (M14)

**Job:** play and fondness. Each picks Me, `{partner}` or Both of us for 10 traits ("…to adopt a third plant by accident"). Answers are stored as `me` / `partner` / `both` from the answerer's view and normalised to people when compared.

**Reveal:** "You agree, it's Deniz!", "You agree: both of you", or the best moment, **"You both said ME"** (confetti, never framed as conflict). **Results:** ring "Agreed on X of Y", then "You both said ME" moments, then "Ones to argue about over dinner".

### 4.4 Deep Talk Ladder (M14)

**Job:** escalating, reciprocal self-disclosure (Aron's 36 questions). Six prompts on rungs warm-up (depth 1), closer (2), deep (3), never past the round's depth cap. The rungs are the depths the deck has up to the cap, and the six prompts are split evenly across them (three rungs: 2 each; two rungs: 3 each; one rung: 6). Prompts are ordered by rung.

**Reveal is per prompt:** a prompt's answers open as soon as both have written (rung locks show "Deniz is on rung 2"). Written answers can be edited until the partner has answered that prompt. **Results:** your six exchanges side by side, reactions and Tell me more on each, and **Take it to a call**: one prompt suggested for your next call, which opens the calendar event editor (M13) with the prompt as the title.

### 4.5 Same Page (M15)

**Job:** shared meaning, practical life and the future. `scale` prompts are a slider between two labelled ends (5 steps); `rank` prompts ask for a top 3 out of 5–6 options.

**Reveal:** sliders: both dots start in the middle and slide to each answer, the gap fills amber ("Dots land", §11). Rank: two top-3 lists, shared picks glow. **Results:** "Where you're aligned" first (same slider step or ±1, or ≥ 2 shared top picks), then **Worth a chat**: the one biggest gap with its talk-about-it hint. Never a compatibility percentage. Actions: Take it to a call; Add to bucket list on a shared rank pick (when M16 has the bucket list).

### 4.6 Wish List (M15)

**Job:** affection, novelty and closeness, as small wishes (non-sexual). Swipe right Yes, left Not for me, up Maybe, or the three buttons (always visible). The reassurance line stays on screen: "Only shared yeses are shown."

**Privacy (proved by pgTAP):** Maybe and Not for me answers are never returned to the partner's account: not in reveal, results, history, feed, push or the partner's data export. The results snapshot contains only the shared yes keys. **Results:** "You both want these", each with **Plan it** (calendar event editor, prefilled) and **Add to bucket list** (M16 wires it). If there is no shared yes: "No shared yeses this round. Your answers stay private" and Play again.

### 4.7 Grow Together (M15)

**Job:** the "weak points" game, done kindly: strengths first, weak spots as wishes. Two deck flows (`game_decks.flow`):

- **Check-up** (How Are We Doing): 1. rate every area item of the deck privately on four warm steps (Thriving, Good, Could grow, Wish we had more), with a private note on screen; 2. pick one area to grow this month; 3. finish "I'd love it if we…" (1–200 characters, the partner will see it). **Reveal and results:** shared strengths first (areas both rated Thriving or Good, celebrated), then both wishes side by side ("You both chose this" when the areas match), then "Turn it into a 1-week experiment": pick one wish → an experiment for 7 days, shown on What we've learned and asked about in the weekly check-in (M16). **Ratings are never shown to the partner** (D-G07). If both rated most areas low, results open with a calm note and a link to the repair guide (M16; until then the note alone), without diagnosing anything.
- **Talk** (Repair Kit): `choice`, `rank` and `text` prompts about how each of you argues, pauses and makes up, revealed side by side like Same Page; results end with "Our pause word" when the deck has a prompt marked `special: pause_word`: both words side by side and "Use this one", which saves the couple's pause word (shown in the repair guide, M16).

Free couples can start a check-up once per calendar month (couple time zone); premium any time (D-G04).

### 4.8 Later, not in M14–M16

Hum it (M21D), Guess the song and Who sent it? (M21E) are small games without decks under Beyond games: `14-music.md` §6.

Timed live rounds ("Play now"), make-your-own questions, Memory Lane, Time Capsule, Try-it challenges, the opt-in 18+ deck (D-G06), AI insights and private AI chat. Don't build them early; the data model is ready for insights (§16).

## 5. The Explore tab (M14, extended in M15 and M16)

Mockup: `explore.html`. Top to bottom:

1. **Header** "Explore" with "Play, talk and grow, at your own pace", and the comfort button (top right, opens the comfort sheet, §9).
2. **Presence strip** (M14): when the partner has Flove open, a green live dot, "Deniz is here now", the partner's local time ("08:41 for Deniz, 1 hour behind you") and **Play live** (starts a live round of the last played live-capable type, or opens the type rail). Hidden when the partner is away.
3. **Your move** hero card: the single most exciting state. Priority: a finished round waiting for my reveal ("Ready to reveal", always wins) → a round where it's my turn → this week's check-in (M16) → "Pick for tonight" (one quick and one deeper deck, chosen by time since last play and the shared comfort level). Background image `explore-move` (§12).
4. **In play** rail: active rounds with the duo progress ring (violet me, rose partner) and a status line ("Your turn · 3 of 8", "Waiting on Deniz · 2 of 8", "Rung 2 is open").
5. **Seven ways to play**: mood chips (All + five moods; a mood dims the types that don't fit, the rail stays complete), then the type rail of tall **GameTypeCard**s (176 × 258 dp): background image, animated mark, area eyebrow, name, one line, depth bar (light to deep range), "2 decks · 1 free", minutes. Tap → game type page. In M14 the three M15 types are not shown.
6. **Decks for you two**: a two-column grid of **DeckCard**s (top colour edge, type name, deck title, depth, Free or crown, seen bar "8 of 30 seen" or "30 fresh prompts", a "New" badge when prompts were added since the couple's last round in that deck). Shows up to six decks: open rounds' decks first, then decks with the most fresh prompts that fit the comfort level, premium decks included (crowned). Tap → deck sheet; a crowned deck for a free couple → premium sheet.
7. **Your story so far** (team numbers since the first round: rounds played, new things learned, shared wishes from M15; Know Me in-sync trend) → What we've learned (M15) or history (M14).
8. **Played lately**: the last three rounds → All games (history).
9. **Beyond games** (M16): What fills your cup, Date ideas (matches count), Our bucket list, Had a rough moment? (repair guide). The weekly check-in appears in Your move or as a wide card here.

**New couple:** Your move shows "Pick for tonight" with Little Things and Warm-up to Real; Your story shows "Your first round starts the story"; Played lately is hidden.

**Small screens (360 dp):** the type rail scrolls horizontally with snap; deck grid stays two columns with titles allowed to wrap to two lines; check `small_de`.

### 5.1 The extras (M16)

Mockups: `m16-*.html`. Module `feature:extras`; the page frame, the thread sheet and the wish buttons are shared with the rounds (`core:ui/games`).

- **Weekly check-in:** once a week, Monday to Sunday in the couple's time zone. Intro → six questions on one page (plus the experiment) → waiting → both answers side by side, with a reaction and Tell me more on each. It takes the place of "Pick for tonight" in Your move whenever it needs me, and is a wide card in Beyond games otherwise. Last week's stays until it was opened, and for 3 days after one of us finished it if the other has not (D-249).
- **Date ideas:** a swipe deck with the same three buttons as Wish List, filter chips, "It's a match" once on each phone (D-250), and the matches with **Plan it** and **Add to bucket list**.
- **What fills your cup:** seven ways, 0 to 5 hearts each; two cups that fill, each top three, small ideas for the partner. On Us for both.
- **Bucket list:** ring, filters, tick with hearts, own items can be deleted. Shared wishes, Same Page picks and date matches show where they stand: open, on the list, planned or done.
- **Repair guide:** a breathing circle and five steps with words to say, and our pause word. Nothing is stored.

## 6. Game type page and deck sheet (M14)

Mockup: `type.html`. One page per type: background image header with the mark, area, name, line, meta pills (minutes, prompts per round, async or live), depth bar; a switcher row to jump between types; **How a round goes** (the type's 3–4 steps with icons, text from §4); **Decks** (big deck cards: Free or crown, New, title, description, depth, "N seen · M fresh", See prompts, Start a round or Unlock); **Your rounds** of this type (result line and match strip, tap → past round).

**Deck sheet** ("See prompts"): deck title, type, depth range and total count; prompts already seen (✓, with text and depth dots) and up to three unseen teasers, then "and N more prompts". Start a round (or Unlock with Premium).

**Premium sheet** (not a paywall screen): "One Premium covers you both", what it adds (more decks, Grow Together any time, full history and timeline, everything on What we've learned), "Answers you made stay readable if Premium ends", See Premium / Not now.

## 7. A round from start to finish

Mockups: the seven `play-*.html` pages (each shows intro, play, waiting, reveal and results; jump with the buttons beside the phone).

### 7.1 Start

- **Intro** (first time per type, and from the type page; later rounds skip straight to play with a small "How it works" link): background hero with the type mark, name, line, meta, the steps, and for live-capable types a mode choice: **In your own time** (async, default) or **Together now** (live; enabled only while the partner is present). Shows the round's depth: "Together this round goes up to Personal."
- `start_round(deck)` returns the open round for that deck if there is one (one open round per deck per couple), otherwise draws a new one (§7.6). Premium and the monthly check-up limit are checked on the server (`FLOVE:PREMIUM_REQUIRED`, `FLOVE:LIMIT:grow_monthly`).

### 7.2 Play (GameShell)

Close button (saves; a sheet says "Saved. Pick it up any time." with End round as a quiet option), segmented progress, partner pill ("Deniz is on 3 of 8", "Deniz is here", "Deniz finished"), the PromptCard (who line "About you" / "Guess Deniz", area tag with depth dots, the prompt), the answer input for the kind, and a footer with **Pass** and Next. Every answer is saved at once (`answer` RPC; offline answers queue and retry). Back goes to the previous prompt of the round; answers can be changed until I finish my turn (Deep Talk: until the partner answered that prompt). After the last prompt: **Finish** → `finish_turn`.

### 7.3 Waiting

WaitingOrbit: both avatars orbiting the type mark, the sealed stack ("8 answers sealed"), "We'll tell you when Deniz has played", and a **Nudge Deniz** row (once per round per day; afterwards "Nudged today"). Pushes: one automatic `game_turn` to the partner when I finish first.

### 7.4 Reveal

When both finished, the round is `complete` and the results snapshot is stored. Each partner gets "Ready to reveal" (Your move, feed row, push to the one who finished first). The reveal is a card-by-card flip (RevealCard): tap to flip, verdict with words and icon, both answers, the talk-about-it hint, and the ReactionBar (love, laugh, wow, proud) plus **Tell me more** (opens the card's thread with the prompt quoted; `thread_messages.subject_type = 'game'`, subject = the round prompt). "Skip to results" is always there. Opening the reveal marks it seen for me (`mark_revealed`).

Live rounds and Deep Talk reveal per prompt instead: a card flips as soon as both answered it, for both at the same moment when both are in the round (§8).

### 7.5 Results

Per type (§4): hero with count-up and the shared SyncRing (one ring, two avatars at its foot), the type's sections, then **Play again** ("22 prompts you haven't seen yet"), the type's actions, and Done. Celebrations: confetti on the hero when the result is good for the type; never sad states.

### 7.6 How a round draws its prompts

`private.draw_round` (server, in one transaction):

1. `depth_cap` = the lower of both comfort levels; size = the type's default (§4).
2. Eligible: active prompts of the deck with `depth <= cap`; Know Me only `guess_safe`; `sensitivity = 'sensitive'` only when the cap is 3.
3. Unseen prompts first. Among them, prompts whose `stage` fits the couple get priority (`long_distance` when either profile says they live apart; `new` when together less than 6 months; `living_together`; prompts with no stage fit everyone).
4. Spread areas: no area twice before every eligible area had a turn; keep `reflective` and `growth` tones to at most half of a light type's round. Deep Talk orders by rung (§4.4). Random within those rules.
5. Not enough unseen: fill with the least recently seen. Deck fully seen: Explore and the deck card say "All seen, starting with the oldest" and rounds keep working. Fewer than 4 eligible prompts at all: `FLOVE:DECK_EMPTY` (the deck card says "Coming soon" and can't be started).
6. Each drawn prompt is stored with its **current revision** (`game_round_prompts.rev`) and marked seen for the couple.
7. Check-up decks (`flow = checkup`) are the exception: every round uses all their active area items that fit the couple's stage, in deck order, and seen doesn't apply (the same check-up every month is the point).

### 7.7 Ending and leaving

Rounds never expire. Either partner can End round from the close sheet (confirm); an ended round has no results, and prompts neither of you answered are unmarked as seen. A finished round can't be replayed; Play again draws new prompts. Unpairing ends open rounds.

## 8. Live mode and presence (M14)

- Presence uses a private Supabase Realtime channel per couple (`games:<couple_id>`, authorised by an RLS policy on `realtime.messages` for members). Each app tracks `{user, screen, round_id}` while Explore or a round is on screen. Presence only shows that the partner is in Explore or in a round, never what they type. Home joins the same channel as `home` (D-231): it shows on Home that the partner has Flove open, and it never counts as "ready to play" in Explore or in a round.
- Live rounds (`mode = 'live'`) reveal per prompt. When both are in the same round, a broadcast `flip` makes the card turn for both at once; when one leaves, the round simply continues async. The server stays the source of truth: the app re-fetches `get_round` after every broadcast.
- This or That live: the 5-second ring per pair; a pair with no pick is passed.
- Both local times are shown wherever times appear in Explore: "Thursday 20:00 for you, 19:00 for Deniz".

## 9. Comfort level (M14)

The comfort sheet (Explore header and round intro): Light ("Funny, everyday, easy to answer on the go"), Personal ("Feelings, memories, what you notice in each other"), Deep ("Dreams, fears you outgrew, how you handle hard things"). Default Personal. Below: "Together you go up to Personal. Neither of you sees the other's level, only the shared one." Saved with `set_game_comfort`; a change applies to the next round, not to open ones.

## 10. History, past rounds and What we've learned

- **Our games** (`history.html`, M14; timeline and charts M15): rounds still open on top, then finished rounds by month with the result line and a strip of matches; filter chips by type; team stats (rounds, things learned, reactions). M15 adds "Rounds by type" and "Know Me over time" (all guesses in sync so far, added up round by round, D-227).
- **A past round** (`past-game.html`, M14): the stored snapshot: summary (ring, new things, reactions, threads), when each of you played (each in their own local time), every card expandable to both directions with reactions and its thread, Things you learned, Play again. **Own-answer controls** on each of my answers: **Keep out of insights** (sets `private_insights`) and **Delete my answer** (confirm; the answer becomes "Deleted" for both and the results are recomputed without it). Nobody can change or delete the partner's answers.
- **What we've learned** (`learned.html`, M15): love map over the 13 areas as a flower (petal length = explored together, line inside = how often guesses land, D-221), Things you learned wall, Shared strengths (from Grow Together, never ratings), This month's experiment (Did we try it this week? Yes, we did / Not yet / Change it), Wishes you share (planned, on the bucket list, done), and a disabled "Insights, later" card ("Turns on only when you both say yes").
- **Free and premium** (D-G04): free couples see their last 10 finished rounds, every round finished while premium, the love map and counts on What we've learned and the current experiment; premium sees the full history, the timeline charts and everything on What we've learned.

## 11. Motion

Motion marks the moments that matter: the reveal, a match, something new. Everything else stays still. All of it turns into simple fades with the system's "remove animations" setting (`ANIMATOR_DURATION_SCALE = 0`), and nothing depends on motion to be understood. Specs (the mockups show each one; `principles.html` → Motion has live demos):

| Motion | Where | Spec | Compose |
|---|---|---|---|
| Flip reveal | RevealCard, Know Me card turn | 850 ms, cubic-bezier(.2,.8,.2,1), rotateY 180° | `graphicsLayer { rotationY; cameraDistance = 12 * density }` |
| Heart burst | match, shared yes | 20–30 hearts rose → violet, 1.3 s ease-out, random spread, fade from 70 % | `ParticleBurst` on Canvas |
| Discovery sparkle | a miss ("Now you know") | 12–14 violet stars, 1.1 s | `ParticleBurst(kind = Stars)` |
| Confetti | results hero, "You both said ME" | 30–36 pieces, 1.6 s | `ParticleBurst(kind = Confetti)` |
| Count-up and ring | results hero | count 1.2 s, ring 1.6 s, ease-out cubic | `Animatable` + `drawArc` |
| Dots land | Same Page reveal | 900 ms; partner's dot 300 ms after mine; gap fills amber | `animateFloatAsState` |
| Type marks | GameTypeCard, intro, waiting | each type's mark loops slowly (2.4–3.2 s), stops inside play | `TypeMark(type)`, Canvas (no Lottie) |
| Card in | lists, reveal cards | 450–600 ms spring, 60–120 ms stagger | existing motion tokens |
| Waiting orbit | WaitingOrbit | avatars orbit in 8 s, rings pulse | `rememberInfiniteTransition` |

Performance on the S7 Edge: particle counts above are the maximum; draw on one Canvas, no per-particle composables; stop infinite transitions when off screen.

## 12. Art: background images

Every Explore surface with an image uses it as a **background that text sits on** (D-G09): type cards, the type page and intro header, deck cards, the Your move hero, Your story, and the M16 cards. The list of images Burak generates, with prompts, sizes, safe areas and file names, is in `art/README.md` → "Explore and games backgrounds".

- Until a file exists, `ArtBackground(key)` draws a **code-made placeholder** of the same size: the type's colour as two soft radial gradients on `card`, a faint pattern, and (on type surfaces) the type mark. No placeholder files, no dashed IMG boxes in Explore. The three old card assets (`art_card_1..3`) may decorate three deck cards, as in the mockups.
- `ArtBackground` always adds a scrim (gradient from `bg` at 0 % to 85 %) under the text area, so text stays readable on any image (4.5:1).
- Decks have an optional `art_key`; a deck without its own image uses its type's background.

## 13. Components to build

In `core:designsystem` (shared, in the gallery) and `feature:games` / `feature:explore`. Names are suggestions.

| Component | What |
|---|---|
| `ArtBackground` | Background image or placeholder with scrim (§12). |
| `TypeMark` | The seven animated marks, 72 dp default, `animate` flag. |
| `GameTypeCard` | Tall card (§5.5). |
| `DeckCard`, `BigDeckCard` | Explore grid card and the type page card (§5.6, §6). |
| `DuoProgressRing` | Two concentric rings: violet me, rose partner. |
| `DepthBar`, `DepthDots` | A type's depth range; a prompt's depth. |
| `PresenceStrip` | Live dot, partner local time, Play live. |
| `GameShell` | Close with save sheet, segment progress, partner pill, prompt slot, footer with Pass. |
| `PromptCard` | Who line, area tag with depth dots, flips between self and guess. |
| `ChoiceTiles`, `ScaleHearts`, `TwoWayPick`, `WhoPicker` | Inputs; 48 dp minimum targets, choice tiles 112 dp tall. |
| `LineSlider`, `RankTopThree` | Same Page inputs, reused in the reveal. |
| `ConsentSwiper`, `SharedWish` | Swipe stack plus three buttons and the reassurance line; a shared wish with what to do with it. |
| `AreaRater`, `AreaPicker`, `WishField`, `ExperimentCard` | The check-up's three steps and the week it leads to. |
| `DotLine`, `DotMap`, `RankCompare` | Both answers on one line, all lines of a round, both top threes. |
| `LoveMapChart`, `TypeBars`, `TrendChart` | Love map, rounds by type and Know Me over time; a tap reads a value. |
| `AreaRater`, `AreaPicker`, `WishField` | Grow Together check-up steps with the private note. |
| `WaitingOrbit` | Waiting state with sealed stack and nudge row. |
| `RevealCard`, `ReactionBar` | Flip card with verdict, answers, hint, reactions, Tell me more. |
| `SyncRing` | Shared result ring with count-up and avatars. |
| `LearnedCard` | "Now you know" cards in a horizontal rail. |
| `ParticleBurst` | Hearts, stars, confetti; respects reduce motion. |
| `ComfortSheet`, `DeckSheet`, `GamePremiumSheet` | Bottom sheets (§6, §9). |
| `HistoryTimeline`, `PastRound` | History list and the past round with own-answer controls. |

## 14. Words that keep it kind

Every string about results goes through this table (EN; German in du-form, same spirit).

| Say this | Not this | Why |
|---|---|---|
| Now you know | Wrong | A miss is new knowledge |
| In sync on 11 of 16 | You scored 69% | A shared count, not a grade |
| Tiny debate | You disagree | Light, part of who you are |
| Worth a chat | Problem area | An invitation, not a verdict |
| You both said ME | Conflict | The funniest outcome stays funny |
| I'd love it if we… | What's missing is… | Weak spots become wishes |
| Passed | Skipped / refused | Passing is always fine |
| Deniz is here | Deniz is waiting for you | Presence, never pressure |

## 15. Accessibility

Buttons beside every gesture (Wish List and date ideas). 48 dp targets. Reduce motion turns loops, flips and bursts into fades; results read fine without animation. Verdicts use words and icons, not colour alone. Secondary text `text2` or lighter on cards (4.5:1). TalkBack reads a reveal card as one sentence: "Deniz picked The coffee machine, you guessed The blender. Now you know."

## 16. Privacy, safety and data for insights later

- Mutual-only reveal for `consent` prompts; `area_rating` answers are never returned to the partner. Both proved by pgTAP.
- Answers can't be edited after the partner has seen them; each person can delete their own answer. No counts of who passed what.
- No game is required for the streak; a finished turn counts as a core action for the streak (M10 hook), never the other way round.
- Push and feed payloads carry keys and names only, never answers.
- New couples don't get depth-3 prompts until both choose Deep; nothing asks what's wrong with the relationship.
- **Ready for an AI analyzer, not building it:** every answer row has the prompt revision (area, depth, measure at that time), role, option key, pass flag, locale and time; `private_insights` per answer; `game_prefs.insights_consent_at` (unused, default null). Wish List prompts are `ai: false`. The analyzer (later) needs both partners to opt in and speaks to the couple about the couple, never "Deniz said X about you".
- Data export (M17) includes the caller's own game answers and the shared results; account deletion removes the caller's answers.
