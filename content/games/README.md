# Game prompts: how to write them

The seed decks for Explore's games live here, one folder per game type and one YAML file per deck. CI turns them into a database migration and applies it to `flove-dev` (the pipeline in `docs/design/12-content.md` §4), so a merged change reaches the app without any manual step. Later the admin panel adds and edits prompts directly in the database; the seed never overwrites a prompt that was edited there.

**There is no limit on prompts per deck.** Add as many as you like, any week. The more a deck has, the longer it stays fresh: a round draws 6 to 12 prompts the couple hasn't seen.

The file format and the checks the script runs are in `docs/design/12-content.md` §3. How each game uses its prompts is in `docs/design/13-explore-games.md` §4. This page is about writing good ones.

## Adding prompts (until the admin panel exists)

1. Open the deck's file and add an item at the end of `prompts:` (copy one of the same kind).
2. Give it a new `key`: the deck's prefix, an underscore and a few words (`lt_` Little Things, `iw_` Inner Weather, `td_` Tiny Debates, `wy_` Would You Rather: Us, `ss_` Sweet and Silly, `uw_` Us in the Wild, `wr_` Warm-up to Real, `am_` After Midnight, `mf_` Map of Our Future, `wv_` What We Value, `cc_` Closer, With Care, `la_` Little Adventures, `hd_` How Are We Doing, `rk_` Repair Kit). Keys are forever: never reuse or rename one.
3. Write it in English only. Explore content has no other languages for now (D-G13); a translation API may translate it in the app later, so plain, clear English translates best: no wordplay that only works in English.
4. Run `python3 tools/content/build_content.py` (from M14 on it understands games) and commit the YAML, the new migration and the manifest. Or just commit the YAML in a PR and ask Claude Code to run the script.

To retire a prompt, set `active: false`; never delete it, because past rounds point to it. Fixing wording is fine at any time: the change becomes a new revision, and old rounds keep showing what was asked then. Changing a prompt's `kind` or its option keys is not allowed once it was played; write a new prompt instead.

## Rules for every prompt

- **Kind and curious.** Every answer should be nice to reveal. If an answer could hurt when the partner reads it, rewrite the prompt.
- **No money amounts, sex, health conditions, exes by name, or grievances.** Money attitudes are fine ("decide fast or sleep on it"), amounts are not. Affection is fine, sexual content is not (an opt-in 18+ deck may come later as its own decision).
- **Weak spots become wishes.** Never "What annoys you about…" or "What's missing". Ask what would make things better ("I'd love it if we…").
- **Short.** One sentence; at most 140 characters, options at most 40 (This or That at most 32, they sit side by side). Translated text later may run longer, so shorter is safer.
- **Fits both of you.** No "he" or "she"; use `{partner}` for the partner's name (Know Me guesses) and "each other" or "the other" elsewhere. Names end in any letter, so "{partner}'s" is fine in English; avoid putting the name where grammar would change it.
- **Works apart and together.** Many couples, like you two, live in different places. Mark prompts that only make sense for some couples with `stage` (`long_distance`, `living_together`, `new`, `kids`) instead of leaving them out.
- **Tag honestly.** `depth` 1 light (easy on the go), 2 personal (feelings, memories), 3 deep (dreams, fears, hard things). `area` is the main relationship area (13 areas in `docs/design/13-explore-games.md` §3.2). `tone` keeps a round from getting heavy. `measure` says what the answer means (preference, perception, satisfaction, wish). These tags drive the draw today and the insights later.
- **A hint is a gift.** The optional `hint` is the "talk about it" line under a revealed card: a warm follow-up question, never advice.

## Per game type

| Type | What makes a good prompt | Avoid |
|---|---|---|
| Know Me (`know_me`) | Warm, practical or funny things you can guess: habits, comfort, how you like support or good news. Write a `self` text ("Your karaoke move?") and a `guess` text ("{partner}'s karaoke move?"). Options that make people laugh at the reveal. Must be `guess_safe: true`. | Guessing doubts, dislikes, fears of loss, or anything that would hurt to get right ("What would make me leave?"). |
| This or That (`this_or_that`) | Two short, equally lovable options and a tiny context ("Cosy mode:"). The fun is in the "tiny debates". | Options where one is clearly the "good" answer. |
| Who's More Likely (`most_likely`) | Silly or sweet traits starting with "…" ("…adopt a third plant by accident"). The best reveal is "You both said ME". | Anything that shames or blames ("…forget my birthday", "…be late again"). |
| Deep Talk Ladder (`deep_talk`) | Open questions that invite a story. Depth 1 warm-ups, 2 closer, 3 deep; a deck needs prompts on every rung it covers (at least 4 per rung). | Yes/no questions, "why are you like this" questions, anything about the relationship's problems. |
| Same Page (`same_page`) | Sliders with two lovable ends (`low`, `high`) or a top-3 out of 5–6 options. About values, plans, everyday life. Good hints help with the one gap that results show. | Questions with a right answer, life decisions that are too heavy for a game (children, religion) unless a deck is made for it. |
| Wish List (`wish_list`) | Small, concrete wishes two people could do this month, near or far. Only shared yeses are ever shown, so wishes can be a little brave. `sensitivity: consent`, `ai: false`. | Sexual wishes (not in these decks), wishes that point at a flaw ("You listening more"). |
| Grow Together (`grow_together`) | Check-up decks: short area labels people rate ("Feeling heard"). Talk decks (Repair Kit): how each of you argues, pauses and makes up, asked kindly. | Ratings of the partner as a person; anything that reads like a verdict. |

## Checklist before you commit

- Read it aloud once.
- Imagine both answers revealed side by side: is it still a nice moment?
- Is the key new, and are the tags right?
