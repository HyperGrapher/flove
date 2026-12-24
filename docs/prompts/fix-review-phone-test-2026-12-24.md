# Prompt: fix the findings of the phone test review of 2026-12-24

Paste the part between the lines into a new Claude Code session in the `flove-android` environment. It fixes the review of PR #54 (profile photo, Dev button). PR #54 is not merged yet, so the fixes go into **PR #54 itself**, on its branch `claude/beautiful-clarke-n8tdbd`. Merge the review PR into that branch first, so the review file is there.

One choice is in it (H1): the prompt puts the Settings gear on set-up's Pair step for **everybody**. If you want it only for testers, add this line at the end: "H1: show the gear only when the profile is a tester and the build has the dev tools."

---

Fix the findings of the code review in `docs/reviews/review-phone-test-2026-12-24.md` (High H1, Medium M1 to M4, Low L1 to L3).

Read `CLAUDE.md`, `docs/progress/PROGRESS.md`, `docs/progress/decisions.md` (D-49, D-50, D-60 and the last one), `docs/plan/M04a-solo-testing.md`, `docs/design/04-screens.md` §1 and the Settings and DevTools parts, and the whole review first. Then `git fetch origin && git checkout claude/beautiful-clarke-n8tdbd && git pull && git merge origin/master` and keep working on PR #54 (don't open a new PR). Follow the workflow in `CLAUDE.md`: add the `tests-only` label while you work, meaningful commits, `./gradlew affectedCheck` before each push, record and open every changed screenshot (including `small_de`), subscribe to the PR and fix CI failures. Remove the label on the final push. Don't merge.

Rules:
- **Before you fix a finding, confirm it in the code.** The review was done by reading only. If a finding is wrong, skip it and say so in the PR description with its id.
- Each fix gets a test where a unit, Robolectric or screenshot test can show it. Name the finding id in the test name or a comment.
- Stay inside `feature/onboarding`, `feature/devtools`, `core/ui` (`DevToolsEntry`), the avatar and memory photo upload in `core/data` and `core/network`, the app's start and shell, and the docs named below. No backend migration and no Room change are needed; if you think one is, stop and say so in the PR.
- Don't touch `m20-location` or `promo-video`.
- Design-system tokens and components only. Every new UI string in EN and DE (du-form).
- **Decision numbers:** D-318 to D-330 belong to PR #50, and D-331 to D-339 are kept for its review. This PR uses D-340 and up. If D-340 is taken on `origin/master` or `origin/m20-location` when you start, take the next number after the highest you find.
- No new dependencies.

**In this order (one commit or more per item):**
1. **M3** renumber this PR's D-320 to **D-340**: `decisions.md`, `04-screens.md`, `PROGRESS.md` and the PR description. Afterwards `git grep -n "D-320"` finds it only in this review and this prompt.
2. **H1** a gear on set-up's Pair step:
   - `StepFrame` gets optional top bar actions; `PairStep` shows the same gear as `PairingRoute` (same icon and spoken label), and `OnboardingRoute` takes `onOpenSettings`.
   - The app hosts set-up in its own small navigation, like `shell/PairingHost.kt` (Settings, its pages and the Widgets page on top of set-up, Back returns to the step). Share the code with `PairingHost` if that stays simple. When a pairing succeeds while Settings is open, the app goes to the five tabs as it does from the Pairing screen.
   - Signing out and deleting the account from there work as from the Pairing screen.
   - Tests: the Pair step has the gear and the other three steps don't; a tester with `onboardingStep = 3` and no couple can open Settings and sees the Developer row; Back returns to the Pair step. Record `Onboarding_Pair_modern_en` and `Onboarding_Pair_small_de` again.
   - Correct D-340: what the gear on the Pair step is for, and that a never-paired account stands in set-up, not on the Pairing screen. Update `04-screens.md` ("Without a partner, Settings opens from …").
3. **M1** uploads that can be repeated: `upsert = true` in `uploadAvatar` and `uploadMemoryPhoto` (`SupabaseDataSources.kt`); leave letters as they are. Check that the update and select policies of both buckets allow it (they do in `20261217100000_pairing.sql`). Give `FakeStorageDataSource` a way to refuse a second upload unless it overwrites, and test in `AvatarTests`: the upload arrives, the profile update fails with a network error, the retry succeeds and the profile points at the photo. The same for a memory photo whose first answer was lost.
4. **M2** Settings → Developer always answers: the overlay opens on the request for a signed-in tester, also when the server can't be asked. App info, logs and the gallery work without it. The Test partner page shows why it isn't available, no connection or not allowed (naming section E of `docs/setup/before-you-start.md`), with "Try again" (EN and DE). An account that isn't a tester still never sees anything, a sign-out closes DevTools, and a request that was not answered is forgotten, so DevTools never opens by itself later. Update D-50's note. Screenshots of the new state, modern-en and small-de.
5. **L3** a Robolectric test in `feature:devtools` that calls `open()` on the real `DevToolsOverlayEntry` and sees DevTools: for a tester, for a tester without a connection (M2), and not for others.
6. **L2** log why a photo was refused (`FloveLog.w`, the kind of error only, never the address or file name), and use the picture as it is when its rotation can't be read, as `MemoryImages.kt` does. One test for each.
7. **L1** docs and comments: `docs/setup/testing-alone.md` (two places: Us → Settings → Developer → Test partner; before pairing: the gear), `docs/plan/M04a-solo-testing.md` (§3 entry, phone test steps 4 and 7), `DevToolsEntry.kt`, `TestPartnerUiState`, and a line "*Replaced by D-340 …*" under D-49 and D-60 (D-50: what changed in M2), in the style already used in `decisions.md`.
8. **M4** and the PR description, from `docs/prompts/pr-template.md`: what was fixed by id and what was skipped and why. Replace "Before you test" with: "Don't install `dev-pr-54` or a new `v0.1.n` over a `dev-pr-50` build: the phone's database there is version 15, here it is 14. After this PR is merged, `master` goes into `m20-location`, and both are tested on the next `dev-pr-50`, which installs over the one on the phone." Put the same in `PROGRESS.md` under "Phone test 2026-12-23". The phone test script then has: a photo from the gallery in Settings (S7 and the newer phone), it is there after closing and opening Flove, and on the partner's phone; airplane mode right after picking, then online again, the photo arrives; Settings → Developer in airplane mode opens and shows the logs; no "Dev" button anywhere; optional, with a new account: set-up, step 4, gear → Developer → Test partner → create.

At the end, post one comment on PR #50: after #54 is merged, merge `master` into `m20-location` (the only expected conflict is `decisions.md`: keep both sides), and change "Dev → …" in #50's phone test script to "Us → Settings → Developer → …".

---
