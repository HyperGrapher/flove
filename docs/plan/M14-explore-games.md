# M14: Explore and games

**Goal:** the Explore tab with the 14 games of the old app in 7 mechanics, played turn by turn with a shared shell, and results that celebrate what you share.

**Depends on:** M13. **Branch:** `m14-games`.

**Read first:** mockups `09-explore.html`, `10-game.html`; `02-backend.md` §4.10; `12-content.md` §3; old repo (read-only) `scripts/exploreSeedCatalog.mjs` and `convex/exploreGamesV2/results.ts` in HyperGrapher/flove-convex-app for the game content and result rules.

## Scope

**In:** game content in `content/games/*.yaml` (14 games, EN/DE, 5 free + 9 premium, rewritten not copied), game tables and functions, results per mechanic, streak hook (a finished turn counts as a core action), `feature/explore` (Explore tab: Your turn, mechanic chips, game cards with premium crown), `feature/games` (game shell, prompt kinds, results), feed rows and Needs you (`game_turn` when it's my turn), pushes.

**Out:** check-in, date ideas, love languages, bucket list, repair guide (M16; their Explore entries are absent until then).

## Backend

1. Content pipeline extended to games (`build_content.py` validates mechanics, prompt kinds and option counts).
2. Migration from §4.10 (games part); functions: `start_game(game_key)` (one active session per game per couple; premium check), `answer_prompt(session, prompt_key, value)`, `finish_turn(session)`, `game_results(session)` (per mechanic rules), `abandon_game(session)`, `explore_state()` (active sessions with whose turn, last results).
3. Reveal: partner responses visible after I finished my turn; `consent` prompts reveal only mutual yes (the other answers are never returned to the partner, even after both finished).
4. pgTAP `110_games.test.sql`: premium gate, turn reveal, consent privacy, results for each mechanic on fixtures, streak hook.

## Android

1. Explore tab: header, "Your turn" row (rose edge cards), mechanic filter chips with mechanic colours, game cards with mechanic art placeholder (mockup asset images allowed on 3 cards), minutes, crown pill for premium (tap → Premium screen when not premium).
2. Game shell: progress bar, partner status pill, prompt, choice tiles (2×2), scale (5 hearts or 1–5 slider), text, rank (drag to reorder or tap order), consent (Yes / Maybe / No with reassurance "Only shared yeses are shown"). Back confirms leaving; progress saved per prompt.
3. Results: both answers or matches per mechanic, celebration on high agreement, "Play again" and "Discuss" (opens a thread with `subject_type = 'game'`).
4. Feed rows: `game_turn`, `game_finished`.

## Strings

Mechanic names and descriptions, game UI, results texts: EN/DE; game content in YAML.

## Tests

- Unit: shell navigation and validation per prompt kind, rank reorder logic, results rendering per mechanic.
- Screenshot: Explore (free couple, premium couple, your turn), game shell for each prompt kind, results for each mechanic (7). modern-en + small-de.

## Acceptance criteria

- All 14 games playable start to finish by two phones; premium games locked for free couples.
- Consent prompts never reveal a non-mutual answer (pgTAP proves it).

## Phone test script

1. Explore → filter "Know me" → start "Read My Mind" → answer all prompts → "Waiting for" your partner.
2. Girlfriend: Feed shows "Your turn" → play → both see results with matches.
3. Play a "Closer" game: answer one item Yes on one phone and No on the other → results do not show that item.
4. Without test premium, tap a crowned game → Premium screen; with test premium it starts.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): take the partner's turn in the games. Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M14"), add a pgTAP case, and mention it in the PR.
