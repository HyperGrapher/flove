# M16: Explore extras

**Goal:** the rest of Explore: the weekly check-in, date ideas (swipe and matches), the love languages quiz, a shared bucket list, and the repair guide.

**Depends on:** M14. **Branch:** `m16-explore-extras`.

**Read first:** mockup `09-explore.html`; `02-backend.md` §4.10 (check-ins, date ideas, bucket, love languages); `12-content.md` §5.

## Scope

**In:** content (`checkin.yaml` 6 questions, `date-ideas.yaml` 120 ideas with tags and premium flags, `love-languages.yaml` 30 paired statements with scoring, `repair-guide.yaml` 12 cards), tables and functions, the Explore sections, feed rows (`checkin_done`, `date_idea_match`, `bucket_item_added`, `bucket_item_done`) and Needs you for this week's check-in, love language shown on profiles and in Us.

**Out:** AI-generated suggestions, location-based date ideas.

## Backend

1. Tables from §4.10 (remaining), RLS, functions: `start_or_get_checkin()` (this ISO week), `answer_checkin(...)`, check-in reveal after both answered; `vote_date_idea(id, vote)`, `date_idea_matches()`, `next_date_ideas(limit)` (unvoted, premium-aware); `save_love_language_result(scores)` (sets `profiles.love_language`); `add_bucket_item`, `toggle_bucket_item`, `delete_bucket_item`.
2. Repair guide is content only (no user data).
3. pgTAP `120_explore_extras.test.sql`: one check-in per week, reveal rule, matches only when both yes, love language result own only, bucket RLS.

## Android

1. Explore top: weekly check-in card (states: start, waiting, revealed); Check-in screen (6 questions, scale + short text), reveal side by side.
2. Date ideas: swipe deck (Yes / Maybe / No buttons as well as swipe for accessibility), matches list on Explore and in its screen, "Plan it" → Event editor (M13).
3. Love languages quiz: 30 pairs, progress, result with both partners' results when both did it, short tips.
4. Bucket list: list with add, check off (who and when), delete own.
5. Repair guide: card pager with gentle steps, no data stored.

## Strings

All texts EN/DE; content in YAML.

## Tests

- Unit: swipe deck state, quiz scoring, check-in state.
- Screenshot: Explore full (all sections), check-in (each state), date ideas deck and matches, quiz question and result, bucket list, repair guide card. modern-en + small-de.

## Acceptance criteria

- Check-in reveals only after both answered; date ideas both swiped Yes appear as matches on both phones; quiz result shows on both profiles.

## Phone test script

1. Explore → "This week's check-in" → answer → partner gets "Your turn"; after both, answers side by side.
2. Date ideas: both swipe the same idea Yes → "It's a match" on both, listed on Explore → "Plan it" opens the event editor.
3. Love languages: both take the quiz → Us shows both results.
4. Add three bucket list items, tick one off on the other phone.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): weekly check-in, date-idea swipes and matches, bucket-list item. Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M16"), add a pgTAP case, and mention it in the PR.
