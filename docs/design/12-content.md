# Content: questions, games, date ideas

Content is data, written as reviewable files in the repo, compiled into Supabase data migrations. Daily questions are in English and German. **Explore content (game decks and prompts, check-in, date ideas, What fills your cup, repair guide) is in English only** (D-G13); other languages come later through in-app machine translation (§3.4).

## 1. Layout

```
content/
├─ questions/
│  ├─ categories.yaml          slug, sort, names in en/de
│  ├─ light-everyday.yaml      one file per pack (category)
│  ├─ deep-dreams.yaml
│  └─ ...
├─ games/
│  ├─ README.md               rules for writing game prompts (read before adding any)
│  ├─ know-me/little-things.yaml     one folder per game type, one file per deck
│  ├─ this-or-that/tiny-debates.yaml
│  └─ ...
├─ checkin.yaml               weekly check-in questions
├─ date-ideas.yaml
├─ cup.yaml                  What fills your cup: the seven ways, a line and small ideas each (M16)
└─ repair-guide.yaml          short cards for the repair guide
tools/content/
├─ build_content.py           validates and compiles content/ into SQL
└─ test_build_content.py      unit tests for the script
supabase/migrations/<timestamp>_content_v<N>.sql   generated, committed
```

## 2. Question file format

```yaml
category: deep-dreams
premium: false
questions:
  - key: dream_trip              # stable forever; never reuse a deleted key
    kind: pick_one               # guess | pick_one | yes_no | write
    depth: 2                     # 1 light, 2 medium, 3 deep
    tags: [travel, future]
    en:
      prompt: "If {partner} could pack a bag tonight, where would they go?"
      options: ["Beach", "Mountains", "A big city", "Somewhere new"]
    de:
      prompt: "Wenn {partner} heute Abend die Tasche packen könnte, wohin ginge die Reise?"
      options: ["Ans Meer", "In die Berge", "In eine Großstadt", "Irgendwohin, wo wir noch nie waren"]
```

Rules checked by the script:
- `key` unique across all files; `kind` valid; options present for `guess`, `pick_one` (2–4 options) and absent for `write`; `yes_no` options are fixed by the app (no options in the file).
- Every active item has `en` and `de` (later `tr`, see `08-i18n.md`), with the same number of options and the same placeholders.
- Prompt length ≤ 160 characters, option length ≤ 40 (fits the small screen).
- `{partner}` is the only placeholder.
- Removing an item: set `active: false`, never delete (answers reference it).

## 3. Games

Seven game types are fixed in code (`13-explore-games.md` §4). Decks and prompts are content: seeded from `content/games/` by the pipeline, and later edited and extended in the admin panel. **There is no cap on prompts per deck**; Burak and his girlfriend add prompts every week. How to write good prompts (tone, kindness, per-type rules, examples): `content/games/README.md`.

### 3.1 Deck file

```yaml
deck: little-things            # stable key forever, a-z 0-9 and -, never reused
type: know_me                  # know_me | this_or_that | most_likely | deep_talk | same_page | wish_list | grow_together
premium: false
sort: 1                        # order within the type
flow: standard                 # standard | checkup (checkup only for grow_together)
art: deck-little-things        # optional background key (art/README.md); default: the type's background
stage: []                      # optional: new | long_distance | living_together | kids
en: { title: "Little Things", description: "Everyday habits, comfort and funny self-knowledge" }
prompts:
  - key: lt_free_saturday      # stable key forever, unique across all decks: a-z 0-9 _, max 60
    kind: choice               # choice | scale | who | text | rank | consent | area_rating
    depth: 1                   # 1 light | 2 personal | 3 deep
    area: love_map             # one of the 13 areas
    area2: fun_play            # optional second area
    tone: playful              # playful | warm | reflective | growth
    measure: preference        # preference | perception | satisfaction | wish
    guess_safe: true           # required true in know_me decks
    sensitivity: normal        # normal | sensitive (only when both chose Deep) | consent (wish_list only)
    stage: []                  # optional, same values as the deck
    ai: true                   # default true; false for wish_list and anything private
    special: pause_word        # optional marker the app understands; today only pause_word (a text prompt in Repair Kit)
    options:                   # choice and rank only: stable keys with the English label
      - { key: still_in_bed, en: "Still in bed, proudly", icon: bed }   # icon optional, from content/games/option-icons.txt
      - { key: exploring, en: "Out exploring" }
      - { key: project, en: "Deep in a project" }
      - { key: texting_you, en: "Already texting me" }
    en:
      self: "Your free Saturday, no plans. By noon you are…"
      guess: "{partner}'s free Saturday, no plans. By noon {partner} is…"   # know_me only
      hint: "What did a perfect lazy day look like when you were a kid?"     # talk-about-it hint, optional
```

Text sits under `en:` so the source language is explicit; there are no other locale blocks in game files (D-G13).

Per kind: `choice` 2–4 options (`this_or_that`: exactly 2); `scale` 5 steps, with `low` and `high` labels when it is a two-ended slider (`same_page`) and none for hearts (`know_me`); `who`, `consent` and `area_rating` have no options (the app has fixed answers); `text` has no options; `rank` 5–6 options (players pick a top 3). `area_rating` prompts name the area as their `self` text ("Laughing together") and their `area` must be set.

### 3.2 Rules the script checks

- Keys unique across all game files and never reused; a key that disappears from the YAML is an error (set `active: false` instead).
- `type` valid and the folder matches it; every prompt kind allowed for the type (`13-explore-games.md` §4); `flow: checkup` decks contain only `area_rating` prompts.
- Every prompt has `en` with `self` (and `guess` in Know Me) and every option an `en` label; any other locale block is an error (D-G13). `{partner}` is the only placeholder.
- Length: `self`/`guess` ≤ 140 characters, option labels ≤ 40 (`this_or_that` ≤ 32, they sit side by side), `hint` ≤ 120, deck title ≤ 40, description ≤ 140.
- An option's `icon` is a name in `content/games/option-icons.txt`, the list the app has pictures for. Without one the app shows a sparkle. Wishes (`consent`) and check-up areas (`area_rating`) have no options, so they may carry an `icon` of their own on the prompt.
- `know_me` prompts have `guess_safe: true`; `wish_list` prompts have `sensitivity: consent` and `ai: false`; `depth` within 1–3; tags from the allowed lists.
- A prompt's `kind` and option keys can't change after the first content migration that contains it (compared with the manifest): make a new prompt instead. Text, labels, hints, depth and tags can change; the migration adds a revision.
- Warnings (printed, not errors): a deck with fewer than two rounds' worth of prompts, an area used by fewer than two prompts in a deck, and the same option list repeated in two prompts.

### 3.3 Snapshots and later edits

Answers point to the prompt revision that was shown (`02-backend.md` §4.10), so editing a prompt never changes old rounds. The seed never overwrites a prompt that was edited in the admin panel (`admin_edited_at` set); in that case the script's migration leaves it, and the PR notes it.

### 3.4 Language: English now, machine translation later

Game content is written and edited in English only, so adding and editing prompts every week never means keeping several languages in sync. The app shows it in English on every phone, also when the rest of the app is German. App UI around it (type names, buttons, verdicts, results texts, area names) stays in English and German as app strings.

Later (not in M14 to M16), an in-app translation API can translate content on demand. The data is ready for it: a translation belongs to one immutable revision, so it can be cached as `game_translations(prompt_id, rev, locale, body, source, created_at)` and never goes stale; an edit makes a new revision, which is translated again on first use. Option keys never change, so answers and results don't depend on the language shown. Free-text answers (Deep Talk, wishes) stay in the language they were written in.

## 4. Pipeline

1. Edit or add YAML in `content/`.
2. Run `python3 tools/content/build_content.py` → validates everything and writes one new migration `supabase/migrations/<timestamp>_content_v<N>.sql` containing idempotent upserts (`insert ... on conflict (key) do update`) for changed items only, compared with a committed manifest `content/.manifest.json` (key → hash).
3. Commit both the YAML and the generated SQL.
4. CI (`supabase.yml`) runs `build_content.py --check`, which fails if the YAML and the committed migrations disagree, then tests apply them, and on PRs and `master` deploys them to `flove-dev` (`supabase db push`). That is how seed prompts reach the database: every content change is a new forward-only migration, written by the script, applied by CI.
5. Games (from M14): the migration calls `private.seed_game_deck` and `private.seed_game_prompt` (insert new keys, revise changed seed-owned prompts, skip admin-edited ones) instead of plain upserts.

The script uses only the Python standard library plus `PyYAML` (install with `pip install pyyaml` in the sandbox; it is preinstalled on GitHub runners). If PyYAML is unavailable, the files may be JSON instead; pick one format in M06 and record it in `decisions.md`.

## 5. Amount and sources

| Content | Target | Milestone |
|---|---|---|
| Questions | 400+ free across 8 packs, 200+ premium in 4 packs (a year without repeats for free couples) | M06 |
| Games | 14 launch decks (2 per type). Seed: at least two rounds' worth per deck (Know Me 16, This or That 24, Who's More Likely 20, Deep Talk 12 with at least 4 per rung the deck covers, Same Page 16, Wish List 24, Grow Together check-up 12 area items, Repair Kit 12). No upper limit: prompts are added weekly afterwards | M14 (4 types), M15 (3 types) |
| Check-in | 6 weekly questions, tagged with areas, plus the experiment question | M16 |
| Date ideas | 120 (English) | M16 |
| What fills your cup | 7 ways of feeling loved, each with a short line and 3 small ideas | M16 |
| Repair guide | 5 calm steps with words to say | M16 |

- The old question seed (`scripts/questionSeedCatalog.mjs`, about 40 questions) was a starting point for daily questions. **The old app's games and game questions are not used at all** (D-G01): game content starts from `content/games/`.
- Claude Code writes the English and German text of daily questions; German follows the style guide in `08-i18n.md` (du, warm, natural, not word for word). Explore content is English only (§3.4).
- Tone: curious and kind; no questions about money amounts, sex, health conditions, exes by name, or anything that could hurt when revealed. Deep questions are about dreams, values, fears and gratitude, not grievances.
- Burak and his girlfriend review a sample in the M06 PR (the PR lists 20 random questions in both languages). Game PRs (M14, M15) list one whole deck per new type for them to read.

## 6. Selection on the server

`get_today_set()` (see `02-backend.md` §4.2) picks 4 questions a day: one per kind when possible, depth mix 2 light, 1 medium, 1 deep, never repeated for the couple until the catalog runs out, premium packs only for premium couples. Text comes from `question_texts` in the reader's locale with fallback to English.
