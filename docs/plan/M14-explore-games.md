# M14: Explore and games, part 1

**Goal:** the Explore tab and the game engine (decks of fresh prompts, rounds, reveal, results snapshots, history), with the first four game types: **Know Me, This or That, Who's More Likely and Deep Talk Ladder**. It must look and move like the mockups from the first commit that shows a screen.

**Depends on:** M13. **Branch:** `m14-explore-games`.

**Read first:** `docs/design/13-explore-games.md` (the whole file: how Explore and every game work), mockups `docs/mockups/explore-games/` (open `index.html`; `principles.html` for motion, words and components; `explore.html`, `type.html`, `play-know-me.html`, `play-this-or-that.html`, `play-most-likely.html`, `play-deep-talk.html`, `history.html`, `past-game.html`), `02-backend.md` §4.10, `12-content.md` §3–4, `content/games/README.md`, `07-premium.md`, `05-feed.md` (game rows), `art/README.md` → "Explore and games backgrounds". Decisions `D-G01` to `D-G13` in `docs/progress/decisions.md`.

**Do not read or reuse the old Expo app's games, questions or results code** (D-G01). Everything starts from the docs and `content/games/`.

## Scope

**In:**
- Content pipeline for games; the seed decks of the four M14 types (`content/games/know-me/`, `this-or-that/`, `most-likely/`, `deep-talk/`) compiled into a content migration that CI applies.
- Games schema and functions from `02-backend.md` §4.10 (everything except `game_growth`, `game_experiments` and the M16 extras tables), results for the four types, the reveal rule, the realtime presence channel, feed events `game_turn`, `game_finished`, `game_nudge`, `game_reaction`, pushes, Needs you, the streak hook.
- Shared components (§13 of the design doc) in `core:designsystem` with their animations, in the gallery.
- `feature/explore`: Explore tab (§5: header, presence strip, Your move, In play, moods and type rail with the four M14 types, decks grid, Your story so far, Played lately), game type page and deck sheet (§6), comfort sheet (§9), premium sheet, history and past round (§10, without the M15 timeline charts), the free history limit.
- `feature/games`: intro, play shell, the inputs `choice`, `scale` (hearts), `who`, `text`, waiting, reveal (per round and per prompt), results for the four types, Play again, Tell me more threads, reactions, own-answer controls, live mode (presence, simultaneous flips, the This or That 5-second ring).
- Background art: `ArtBackground` with code-made placeholders for every key; real images converted when they exist in `art/generated/` (`tools/art/convert.py`, created here).
- Test partner bot for rounds.

**Out:** Same Page, Wish List, Grow Together, What we've learned, the history timeline charts (M15; their type cards are hidden, not teased). Check-in, date ideas, What fills your cup, bucket list, repair guide (M16; the Beyond games section is absent). Timed live rounds, make-your-own questions, the 18+ deck, the admin panel, AI insights (later). Hiding decks.

## Work order (visual quality first)

1. **Tokens and components before screens.** Game colours, `ArtBackground` (placeholders), `TypeMark` (all seven marks, so the set is consistent), `ParticleBurst`, `SyncRing`, `DuoProgressRing`, `DepthBar`/`DepthDots`, `RevealCard` + `ReactionBar`, `PromptCard`, `ChoiceTiles`, `ScaleHearts`, `TwoWayPick`, `WhoPicker`, `WaitingOrbit`, `GameTypeCard`, `DeckCard`, `BigDeckCard`. Each in the gallery, each screenshotted (including a mid-animation frame for flips and bursts, with `mainClock.autoAdvance = false`), each compared with the matching mockup element before moving on. Existing cards may be updated, or new ones created, when Explore needs it.
2. **Backend and content**, so screens run on real data from the start (no long-lived fakes in screens).
3. **Screens**: Explore → type page → round (intro, play, waiting, reveal, results) for Know Me first, then the other three → history and past round → live mode.
4. **Feed, push, bot, polish**: walk every screen next to its mockup at 411 dp and 360 dp, EN and DE, and fix what differs.

The mockups are HTML; translate their layout, spacing, colours, gradients and motion faithfully into Compose with design-system tokens. Where a mockup uses something Compose on Android 8 can't do cheaply (backdrop blur, CSS filters), use the documented fallbacks (`03-design-system.md`) and note it in `decisions.md`.

## Backend

1. **Migration `…_games.sql`**: catalog tables, `game_types` rows for all seven types (`same_page`, `wish_list`, `grow_together` with `active = false` until M15), play tables, indexes, RLS on every table, `private.game_answer_visible`, the insert-only trigger on `game_prompt_revisions`, `private.seed_game_deck`, `private.seed_game_prompt`, `private.revise_prompt`, `private.draw_round`, `private.game_results` (four types) and the functions from §4.10 (all except the M15 ones). Errors as `FLOVE:CODE`.
2. **Realtime:** the private `games:<couple_id>` channel policy on `realtime.messages` (members only).
3. **Feed and push:** event types and push texts in `private.push_types` (`game_turn`, `game_finished`, `game_nudge`; `game_reaction` feed only), payloads with keys only (round id, type, deck key); `05-feed.md` lists them. Streak: `finish_turn` calls `private.note_activity`.
4. **Content pipeline:** extend `tools/content/build_content.py` for `content/games/` (format and checks in `12-content.md` §3; the script compiles only the types listed in a `GAME_TYPES_LIVE` set, here the four M14 types), unit tests in `test_build_content.py`, manifest entries for games, and the generated content migration. Questions keep working exactly as before (`--check` on the existing content must still pass).
5. **pgTAP** `110_games.test.sql`: RLS for every table (member, non-member, partner before and after reveal); a revision can't be updated or deleted; `kind` can't change after a draw; the seed skips admin-edited prompts and revises changed seed prompts; `start_round` premium gate, one open round per deck, `depth_cap` = lower comfort, Know Me draws only `guess_safe`, `sensitive` only at cap 3, unseen first, stage priority, area spread, deck-used-up fallback, `FLOVE:DECK_EMPTY`; answer validation per kind and role; editing allowed until finish; Deep Talk and live per-prompt visibility; `finish_turn` events and the snapshot; results for each of the four types on fixtures (including passes and the scale "so close"); `delete_my_answer` recomputes results; nudge once a day; `end_round` unmarks seen; `game_history` free limit and `premium_at_finish`; `explore_state` counts (`total`, `seen`, `fresh`, `new_since_last`); comfort is never readable by the partner. `111_games_content.test.sql`: the seeded decks exist with English texts and valid option keys.

## Android

1. **Data:** `GamesRepository` (Explore state, deck prompts, rounds, answers with an offline queue that retries in order, reactions, history), a Room cache for Explore state and open rounds so Explore opens instantly and answers made offline survive process death; realtime presence and broadcast in `RealtimeManager`; deep links `flove://open/round/{id}`.
2. **Explore tab** (`explore.html`): every section in §5 with its states (new couple, open rounds, ready to reveal, partner present). Moods dim types; the type rail snaps; the decks grid is sorted as specified; crowned decks open the premium sheet for free couples.
3. **Game type page and deck sheet** (`type.html`).
4. **Round** (`play-*.html`): intro with mode choice and depth line; GameShell with progress, partner pill, Pass, saved after every answer; Know Me self → guess card turn; This or That two-way tiles; Who's More Likely picker; Deep Talk text with rung locks and per-prompt reveal; WaitingOrbit with nudge; card-by-card reveal with verdicts, hints, reactions and Tell me more; results per type (§4.1–4.4) with count-up, ring and celebrations; Play again; Take it to a call (opens the M13 event editor with the prompt as title).
5. **Live mode:** presence strip on Explore and the partner pill in rounds; Together now on intros when the partner is present; simultaneous flips through the broadcast; the 5-second ring in This or That live.
6. **History and past round** (`history.html` without "Rounds by type" and "Know Me over time", `past-game.html`): open rounds first, months, type filter chips, team stats; the past round with both directions, reactions, threads, Keep out of insights and Delete my answer.
7. **Feed rows and pushes** for the four game events; Needs you for "your turn" and "ready to reveal".
8. **Art:** `ArtBackground(key)` on type cards, the type page header, intro hero, deck cards, Your move and Your story; `tools/art/convert.py` (Pillow) converts any `art/generated/bg-*.png` that exists (`art/README.md`), placeholders for the rest. List in the PR which backgrounds are real and which are placeholders.

## Strings

All UI strings in EN and DE (du-form): type names and lines, mood chips, area names, comfort levels, verdicts, results texts, the words table (§14), push and feed texts. Deck and prompt texts come from the database and are **English only** (D-G13), also on a German phone; leave no space for a language switch on them. Feed rows and pushes that quote a deck title quote it in English.

## Tests

- Unit: rendering of server results per type, Know Me self/guess step state, Deep Talk rung lock state, offline answer queue ordering, Explore "Your move" priority, deck sorting, comfort sheet state, reduce-motion switches.
- Screenshot (modern-en and small-de): every new design-system component in the gallery; Explore (new couple, open rounds and ready to reveal, partner present, free couple with crowned decks); the type page of each M14 type; deck sheet; premium sheet; comfort sheet; for each of the four types: intro, play (each input), waiting, a reveal card (front, mid-flip, back with each verdict), results; history; past round. Compare each with its mockup and say in the PR what still differs.

## Acceptance criteria

- All four types playable start to finish on two phones (or main app + Flove B), async and live, with the app in English and in German (prompts in English in both).
- No prompt repeats for the couple until its deck is used up; editing a prompt's text in the database changes new rounds but not a past round (pgTAP proves it).
- Comfort level caps depth; neither partner can read the other's level.
- Screens match the mockups in layout, colours and motion; animations run smoothly on the S7 Edge and turn into fades with animations off.
- Seed decks reach `flove-dev` through the CI content migration.

## Phone test script

1. Explore on a new couple: Pick for tonight shows Little Things and Warm-up to Real; the type rail shows four types with moving marks; tap "Laugh": Deep Talk dims.
2. Comfort button → choose Light on your phone and Deep on the other → start Deep Talk → every prompt is a warm-up ("Together this round goes up to Light").
3. Know Me → Little Things → answer for you, then guess, for all 8 → Finish → waiting screen → Nudge → the other phone gets "Your turn".
4. Other phone: play → both get "Ready to reveal" → flip every card: hearts on a match, sparkles on "Now you know" → results "In sync on X of 16" with things learned → react to a card, Tell me more → the thread opens on both phones.
5. Both open This or That at the same time → Together now → each pair flips on both phones at once; let the 5-second ring run out once (passed).
6. Who's More Likely → both answer "Me" for the same trait → "You both said ME" with confetti.
7. Play Little Things again → no prompt from step 3 comes back; the deck card says "8 of N seen".
8. Without test premium tap a crowned deck → premium sheet; with test premium it starts. History shows all rounds; open the first → Delete my answer on one card → it shows "Deleted" on both phones.
9. Developer options → Animator duration scale off → reveal and results still read well.

## Setup by Burak

None required. Optional: generate any of the Explore and games backgrounds in `art/README.md` and put them in `art/generated/`; whatever exists when the PR is built is converted, the rest stays a placeholder.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): `play_round` (answers or passes every prompt of the open round in the bot's roles, including Know Me guesses, then finishes its turn) and `start_round` (the bot starts a round of a given deck, so "Your turn" can be tested). Register the handlers in `dev_partner_act` and `dev_partner_do_everything`, add the buttons to the Test partner screen (`DevPartnerActions`, available from M14), add pgTAP cases, and mention them in the PR.
