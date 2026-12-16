# Progress

Claude Code updates this file in every milestone PR: the row's status, the PR link, and a short "Notes" section for the milestone (what's done, what's left, anything Burak should know). Burak's merge makes the row final.

Status values: `not started`, `in progress`, `in review` (PR ready, waiting for Burak's phone test), `done` (merged), `skipped`.

| # | Milestone | Status | PR | Notes |
|---|---|---|---|---|
| M00 | Project skeleton and CI | in progress | | Code done; screenshot goldens blocked, see Notes |
| M01 | Design system | not started | | |
| M02 | Supabase foundation | not started | | |
| M03 | Sign-in | not started | | |
| M04 | Onboarding and pairing | not started | | |
| M05 | Daily questions | not started | | |
| M06 | Question bank and premium foundation | not started | | |
| M07 | Push notifications | not started | | |
| M08 | Partner feed | not started | | |
| M09 | Tonight ritual, appreciations, nudges | not started | | |
| M10 | Streak and Us tab | not started | | |
| M11 | Memories | not started | | |
| M12 | Open When letters | not started | | |
| M13 | Shared calendar | not started | | |
| M14 | Explore games | not started | | |
| M15 | Explore extras | not started | | |
| M16 | Settings and account | not started | | |
| M17 | Widgets | not started | | |
| M18 | Art and motion | not started | | |
| M19 | Live location and places | not started | | |
| M20 | Soundtrack (optional) | not started | | |
| M21 | Hardening | not started | | |
| M22 | Release preparation | not started | | |
| M23 | Google Play Billing | not started | | |

## Notes per milestone

(Claude Code adds a `### MNN` section here when it works on a milestone: chosen library versions, what's left, follow-ups, measured numbers like start time on the S7 Edge.)

### M00

- Done: Gradle 9.9.4 wrapper, version catalog, convention plugins, core modules, five tab modules, Navigation 3 shell with floating tab bar, EN/DE strings, adaptive icon, signing/versioning, `ciCheck`. `assembleDebug`, `assembleRelease`, `spotlessCheck`, `detekt`, `lintRelease`, JVM tests pass locally.
- Not done: Robolectric tests (`TabNavigatorTest`, `StringResourcesTest`, screenshots) could not run in the sandbox because Maven Central returned HTTP 429 (retry-after about 18 h). Goldens are not recorded or reviewed. Versions: see D-11.

## Planning (done)

- 2026-12-16: design docs, 24 milestone plans, CI workflows, setup guide, prompts and art list written. Mockups in `docs/mockups/`. Decisions in `decisions.md`.
