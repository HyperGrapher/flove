# Content: questions, games, date ideas

Content is data, written as reviewable files in the repo, compiled into Supabase data migrations, in English and German.

## 1. Layout

```
content/
├─ questions/
│  ├─ categories.yaml          slug, sort, names in en/de
│  ├─ light-everyday.yaml      one file per pack (category)
│  ├─ deep-dreams.yaml
│  └─ ...
├─ games/
│  ├─ read-my-mind.yaml        one file per game (14 games)
│  └─ ...
├─ checkin.yaml               weekly check-in questions
├─ date-ideas.yaml
├─ love-languages.yaml        quiz items and scoring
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

```yaml
key: read-my-mind
mechanic: know_me     # know_me | open_up | closer | future_us | repair | quick_sparks | values
premium: false
minutes: 10
sort: 3
en: { title: "Read My Mind", description: "Guess how {partner} would answer, then compare." }
de: { title: "Gedankenleser", description: "Rate, wie {partner} antworten würde, und vergleicht dann." }
prompts:
  - key: perfect_sunday
    kind: choice      # choice | scale | text | rank | consent
    en: { prompt: "...", options: ["...", "..."] }
    de: { prompt: "...", options: ["...", "..."] }
```

`closer` games use `consent` prompts (yes / maybe / no; only mutual yes is revealed). `future_us` and `values` use `rank`.

## 4. Pipeline

1. Edit or add YAML in `content/`.
2. Run `python3 tools/content/build_content.py` → validates everything and writes one new migration `supabase/migrations/<timestamp>_content_v<N>.sql` containing idempotent upserts (`insert ... on conflict (key) do update`) for changed items only, compared with a committed manifest `content/.manifest.json` (key → hash).
3. Commit both the YAML and the generated SQL.
4. CI (`supabase.yml`) runs `build_content.py --check`, which fails if the YAML and the committed migrations disagree, then tests apply them.

The script uses only the Python standard library plus `PyYAML` (install with `pip install pyyaml` in the sandbox; it is preinstalled on GitHub runners). If PyYAML is unavailable, the files may be JSON instead; pick one format in M06 and record it in `decisions.md`.

## 5. Amount and sources

| Content | Target | Milestone |
|---|---|---|
| Questions | 400+ free across 8 packs, 200+ premium in 4 packs (a year without repeats for free couples) | M06 |
| Games | The 14 games from the old app (`scripts/exploreSeedCatalog.mjs` in HyperGrapher/flove-convex-app), 8–12 prompts each, 5 free and 9 premium | M14 |
| Check-in | 6 weekly questions | M15 |
| Date ideas | 120 | M15 |
| Love languages | 30 paired statements | M15 |
| Repair guide | 12 short cards | M15 |

- The old question seed (`scripts/questionSeedCatalog.mjs`, about 40 questions) and games seed are a starting point: read them from the old repo (read-only), rewrite in Flove's voice, then extend. Do not copy the old app's code.
- Claude Code writes the English and German text. German follows the style guide in `08-i18n.md` (du, warm, natural, not word for word).
- Tone: curious and kind; no questions about money amounts, sex, health conditions, exes by name, or anything that could hurt when revealed. Deep questions are about dreams, values, fears and gratitude, not grievances.
- Burak and his girlfriend review a sample in the M06 PR (the PR lists 20 random questions in both languages).

## 6. Selection on the server

`get_today_set()` (see `02-backend.md` §4.2) picks 4 questions a day: one per kind when possible, depth mix 2 light, 1 medium, 1 deep, never repeated for the couple until the catalog runs out, premium packs only for premium couples. Text comes from `question_texts` in the reader's locale with fallback to English.
