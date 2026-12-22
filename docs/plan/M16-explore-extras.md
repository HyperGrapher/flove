# M16: Explore extras

**Goal:** the rest of Explore, in the same visual language as the games: the **weekly check-in** (with the Grow Together experiment follow-up), **date ideas** (swipe and matches), **What fills your cup** (the reframed love languages quiz), a shared **bucket list** fed by Wish List and date ideas, and the calm **repair guide**.

**Depends on:** M15. **Branch:** `m16-explore-extras`.

**Read first:** `docs/design/13-explore-games.md` (§5 "Beyond games", §11, §12, §14), mockups `docs/mockups/explore-games/` (`m16-check-in.html`, `m16-cup.html`, `m16-date-ideas.html`, `m16-bucket-list.html`, `m16-repair.html`, and `explore.html` for where they sit), `02-backend.md` §4.10 "Explore extras", `12-content.md` §5, `art/README.md` (the five M16 backgrounds). Decision `D-G05` (What fills your cup).

## Scope

**In:**
- Content: `checkin.yaml` (6 questions, each tagged with an area like game prompts, hearts or short text), `date-ideas.yaml` (120 ideas with tags `apart`, `together`, `free`, `at_home`, `outside`, `planning`, duration, and premium flags), `cup.yaml` (the seven ways of feeling loved with a short line each, and 3 small ideas per way), `repair-guide.yaml` (the five steps of the mockup: Pause, Calm, Listen, Own, Reconnect, each with words you can say). Content in English only (D-G13); the screens' UI in English and German.
- Tables and functions from `02-backend.md` §4.10 "Explore extras"; feed rows `checkin_done`, `date_idea_match`, `bucket_item_added`, `bucket_item_done`; Needs you for this week's check-in.
- Explore: the check-in in Your move (and a wide card in Beyond games), the Beyond games section with backgrounds, matches count, bucket progress.
- Links into the games: the check-in's experiment question (sets the experiment's status; "One more week" extends it 7 days), Wish List and Same Page results get **Add to bucket list**, date idea matches get Add to bucket list and Plan it, Grow Together's gentle note links to the repair guide, the repair guide shows the couple's pause word from Repair Kit (`game_couple_prefs.pause_word`, set in M15).
- What fills your cup shown on Us for both partners (latest snapshot each).

**Out:** AI-generated suggestions, location-based date ideas, turning an experiment into a Tonight ritual.

## Backend

1. Migration `…_explore_extras.sql`: `checkins`, `checkin_answers`, `date_ideas` + texts, `date_idea_votes`, `bucket_items` (with `source`, `source_key`), `cup_results`, RLS; functions `start_or_get_checkin()` (this ISO week in the couple's time zone), `answer_checkin(...)` (with the experiment answer when an experiment is active), reveal after both answered; `vote_date_idea(id, vote)`, `date_idea_matches()`, `next_date_ideas(filter, limit)` (unvoted, premium-aware, `apart` weighted up when the couple lives apart); `save_cup_result(scores)` (0..5 for each of the seven ways; computes `top3`), `cup_latest()` (latest of each partner, plus my earlier ones); `add_bucket_item(title, source, source_key)`, `toggle_bucket_item`, `delete_bucket_item` (own only). `profiles.love_language` stays unused (null).
2. Date idea votes follow the Wish List rule: `maybe` and `no` are never returned to the partner.
3. Content pipeline: extend `build_content.py` for the four files (checks as in `12-content.md`).
4. pgTAP `120_explore_extras.test.sql`: one check-in per week, reveal rule, the experiment answer updates the experiment, matches only when both said yes, non-yes votes invisible to the partner, cup results own write and partner read of the latest only, bucket RLS and delete own.

## Android

1. **Weekly check-in** (`m16-check-in.html`): Explore card states (start, partner answered, waiting, both done); the check-in screen (six questions, hearts and short text, progress saved after each; the experiment question in weeks with an active experiment: Yes / Not yet / Let's change it); side by side with a reaction and Tell me more on each answer; "One more week" for a tried experiment.
2. **Date ideas** (`m16-date-ideas.html`): swipe deck with Yes / Maybe / Not for us buttons beside the swipe, filter chips (For apart, For together, Free, At home), the full-screen "It's a match" moment with a heart burst, matches list with Plan it (M13 event editor, prefilled) and Add to bucket list; "That's all for now" when the deck is empty.
3. **What fills your cup** (`m16-cup.html`): rate the seven ways by tapping 0–5 hearts, no forced pairs; results with two cups filling (animated, fades with reduce motion), each top 3, "You both put X near the top", small ideas from the partner's top 3 (never as homework), "In November your top one was…"; shown on Us for both; retake any time.
4. **Bucket list** (`m16-bucket-list.html`): progress ring, All / To do / Done chips, add field, items with source badge (Wish List, Date ideas, Same Page), tick with a pop and small heart burst recording who and when, delete own.
5. **Repair guide** (`m16-repair.html`): breathing circle (8-second cycle, off with reduce motion), five swipeable steps with words to say, the pause word when set, the counsellor line. Nothing stored.
6. Backgrounds through `ArtBackground` (`bg-checkin`, `bg-cup`, `bg-date-ideas`, `bg-bucket-list`, `bg-repair`; placeholders until generated).

## Strings

UI strings EN and DE; content (check-in questions, date ideas, cup texts, repair guide) English only, in YAML (D-G13).

## Tests

- Unit: check-in state including the experiment question, swipe deck state and button equivalence, cup scoring and top 3 ties (the earlier way in the list wins a tie), bucket filters.
- Screenshot (modern-en and small-de): Explore with Beyond games; check-in (each state, with and without the experiment question, side by side); date ideas deck, match moment, matches; cup quiz and results; bucket list; repair guide (step and pause word). Compare each with its mockup.

## Acceptance criteria

- Check-in reveals only after both answered, and its experiment answer shows on What we've learned.
- Date ideas both swiped Yes appear as matches on both phones; Maybe and No never show to the partner.
- What fills your cup shows both latest results on Us; a shared yes from Wish List or a match can be added to the bucket list in one tap.

## Phone test script

1. With an active Grow Together experiment: Explore → Sunday check-in → answer, including "Did we try it?" → the partner gets "Your turn"; after both, answers side by side, and the experiment card on What we've learned shows the answer.
2. Date ideas: both swipe the same idea Yes → "It's a match" on both → Plan it opens the event editor; Add to bucket list adds it with the "Date ideas" badge.
3. What fills your cup on both phones → Us shows both top 3s.
4. Wish List results → Add to bucket list on a shared yes → tick it off on the other phone → a feed row appears.
5. Repair Kit results → "Use this one" on a pause word → the repair guide shows it.

## Setup by Burak

None required. Optional: the five M16 backgrounds in `art/README.md`.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): weekly check-in (including the experiment answer), date-idea swipes (says yes to a fixed set so matches can be tested), What fills your cup, and a bucket-list item. Register the handlers in `dev_partner_act` and `dev_partner_do_everything`, add the buttons to the Test partner screen (available from M16), add pgTAP cases, and mention them in the PR.
