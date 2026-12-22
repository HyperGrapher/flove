# M15: Explore and games, part 2

**Goal:** the three game types that need the most care, **Same Page, Wish List and Grow Together** (with its one-week experiment), plus **What we've learned** and the full history timeline. Same visual bar as M14: every screen matches its mockup, motion included.

**Depends on:** M14. **Branch:** `m15-explore-games-2`.

**Read first:** `docs/design/13-explore-games.md` (§4.5–4.7, §10, §11 "Dots land", §16), mockups `docs/mockups/explore-games/` (`play-same-page.html`, `play-wish-list.html`, `play-grow-together.html`, `learned.html`, `history.html`, `explore.html`), `02-backend.md` §4.10, `12-content.md` §3, `content/games/README.md`, `07-premium.md`. Decisions `D-G01` to `D-G13`.

## Scope

**In:**
- Seed decks of the three types (`content/games/same-page/`, `wish-list/`, `grow-together/`) added to `GAME_TYPES_LIVE` and compiled into a content migration; `game_types` of the three set `active = true`.
- `game_growth`, `game_experiments`, `game_couple_prefs` (the pause word from Repair Kit results, "Use this one", `set_pause_word`), results for `same_page`, `wish_list` and `grow_together` (check-up and talk flows), the monthly free check-up, `set_growth`, `start_experiment`, `set_experiment_status`, `learned_summary`, feed event `game_experiment_set`.
- Inputs `LineSlider`, `RankTopThree`, `ConsentSwiper`, `AreaRater`, `AreaPicker`, `WishField` in the design system with their reveal animations (dots land, shared picks glow, mutual yes heart burst).
- The three types end to end (intro, play, waiting, reveal, results), their type cards on Explore (now seven) and Your story's "shared wishes" count.
- **What we've learned** (`learned.html`): love map radar (explored together vs. guesses in sync, per area), Things you learned wall, Shared strengths, This month's experiment with "Did we try it this week?", Wishes you share, the disabled "Insights, later" card; free and premium parts as in §10.
- History: "Rounds by type" and "Know Me over time" charts; Explore's Your story links to Learned.
- Wish List results: **Plan it** (event editor prefilled). Add to bucket list arrives with M16 (no button before then).
- The gentle note in Grow Together results (without the repair guide link until M16).

**Out:** check-in and the experiment question in it, date ideas, What fills your cup, bucket list, repair guide (M16). The 18+ deck (D-G06: later, opt-in, its own decision on the Play content rating). AI insights.

## Backend

1. Migration `…_games_part2.sql`: `game_growth`, `game_experiments`, `game_couple_prefs` with RLS (members only), `private.game_results` for the three types, the monthly check-up check in `start_round` (`FLOVE:LIMIT:grow_monthly` for free couples; calendar month in the couple's time zone), the M15 functions, `game_experiment_set` in feed types (no push), `game_types` rows activated.
2. Privacy, proved by pgTAP `112_games_private.test.sql`: a partner can never read my `consent` or `area_rating` answers (direct select, `get_round`, `game_history`, results snapshot, feed payloads), not even after the round is complete or after unpair; the `wish_list` snapshot holds only shared yes keys; strengths are only areas both rated 1 or 2; `game_growth` becomes visible only after both finished; free couples get one check-up a month, premium any time; experiments: one active per couple, status changes by either partner, ends after 7 days.
3. Results tests for the three types on fixtures (slider within 1 step = aligned, rank shared picks, the one biggest gap, check-up `gentle` flag, talk-deck flow).

## Android

1. Same Page: slider and top-3 inputs; reveal with both dots starting in the middle and landing (partner's dot 300 ms later, gap fills amber), top-3 lists with shared picks glowing; results "Where you're aligned" then "Worth a chat" with the hint; Take it to a call.
2. Wish List: swipe stack plus three buttons, reassurance line always visible; waiting; results "You both want these" with a heart burst per shared yes and Plan it; the empty state "No shared yeses this round. Your answers stay private."
3. Grow Together check-up: rate (four warm steps, private note), pick one area, write the wish; reveal shared strengths first, then both wishes ("You both chose this"); "Turn it into a 1-week experiment" → pick a wish → the experiment card. Talk flow (Repair Kit) like Same Page's side-by-side reveal. The monthly limit for free couples shows on the deck card ("Next check-up from 1 February") and opens the premium sheet.
4. What we've learned, the history charts, Explore's Your story linking to Learned; the experiment card's "Did we try it this week?" (Yes, we did / Not yet / Change it).
5. Feed row `game_experiment_set`.

## Strings

All new UI strings in EN and DE (du-form): the three types, rating steps, area names (already from M14), Learned, experiment texts. Prompts and deck texts are English only (D-G13). Kind wording from §14 for gaps and wishes.

## Tests

- Unit: slider and rank state, swipe stack state and button equivalence, check-up step flow, Learned radar data mapping, experiment card states.
- Screenshot (modern-en and small-de): each new input in the gallery; for each of the three types intro, play, waiting, reveal (Same Page dots landed, Wish List shared yeses, Grow Together strengths and wishes), results; the monthly-limit deck card; What we've learned (free and premium); history with charts. Compare each with its mockup.

## Acceptance criteria

- All seven types playable on two phones with the app in English and German (prompts in English); Explore shows seven type cards.
- Wish List and Grow Together privacy rules proved by pgTAP; nothing private appears in feed rows or pushes.
- What we've learned reflects real rounds; the experiment can be started, answered and replaced.

## Phone test script

1. Same Page → Map of Our Future → both play → reveal: the dots slide to each answer; results open with "Where you're aligned", then one "Worth a chat".
2. Wish List → on one phone say Yes to an item and Not for me on the other; say Yes to another item on both → results show only the shared one, with hearts → Plan it opens the event editor with the wish as title.
3. Grow Together (free couple) → How Are We Doing → rate, pick, write a wish on both phones → strengths first, then both wishes → start the experiment → try to start a second check-up this month → premium sheet.
4. What we've learned → the love map shows explored areas; the experiment card asks "Did we try it this week?" → Yes, we did.
5. History → Rounds by type and Know Me over time show your rounds.

## Setup by Burak

None required. Optional: the remaining backgrounds from `art/README.md` (Same Page, Wish List, Grow Together types and decks, `bg-explore-story`).

## Test partner bot (from M04A)

`play_round` from M14 covers the new kinds: it answers `scale`, `rank`, `consent` (a fixed mix of yes, maybe and no) and `area_rating`, and in check-up rounds also sets a focus area and a wish. Add pgTAP cases for the new kinds and mention them in the PR.
