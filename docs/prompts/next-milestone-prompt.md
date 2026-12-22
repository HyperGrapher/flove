# Prompt for each next milestone

After you merged a milestone's PR, start a **new** Claude Code session (same `flove-android` environment) and paste this, with the number filled in:

---

Continue Flove with milestone **MNN** (`docs/plan/MNN-*.md`).

Read `CLAUDE.md`, `docs/progress/PROGRESS.md` and `docs/progress/decisions.md` first, then the milestone file and everything it lists under "Read first". Pull the latest `master` before you branch. Follow the milestone workflow in `CLAUDE.md`: branch, meaningful commits, draft PR early, look at screenshots, `affectedCheck` before each push (`tests-only` label until the final push, which runs the full `ciCheck` in CI), PR description from `docs/prompts/pr-template.md`, ready for review when CI is green. Don't merge.

---

Feedback from phone tests on an open PR goes into the **same** session (or a new one that you point at the PR):

---

I tested the dev APK of PR #N on my phone. Findings:
- (what you saw, on which phone, steps)

Fix these in the same PR, then update the PR description's phone test script if anything changed.

---
