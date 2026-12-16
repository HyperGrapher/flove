# First prompt (M00)

Paste everything between the lines into a new Claude Code session on **HyperGrapher/flove**, with the `flove-android` environment selected (see `docs/setup/claude-code-environment.md`).

---

You're building Flove, a couples app, as a native Android app (Kotlin + Jetpack Compose) on Supabase. The whole plan is in this repo.

Start with milestone **M00**.

1. Read `CLAUDE.md` first and follow it for everything (branches, commits, PRs, tests, screenshots, docs).
2. Then read `docs/design/00-overview.md`, `docs/design/01-architecture.md`, `docs/design/11-ci-cd.md`, `docs/design/10-testing.md` and `docs/plan/M00-skeleton-and-ci.md`. Skim `docs/plan/README.md` for the full roadmap.
3. Check the sandbox can build Android: `echo $ANDROID_HOME` and `$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --version`. If the SDK is missing or a download host is blocked, tell me exactly which host or step failed and stop; I'll fix the environment.
4. Implement M00 on branch `m00-skeleton` in meaningful commits, push early, and open a draft PR titled `M00: Project skeleton and CI`.
5. Look at your screenshots before you call any screen done.
6. When CI is green and the PR description follows `docs/prompts/pr-template.md` (including the phone test script), mark the PR ready for review and stop. Don't merge; I test the APK on my phone and merge myself.

If something in the docs is unclear or wrong, make the sensible choice, write it in `docs/progress/decisions.md`, and mention it in the PR.

---
