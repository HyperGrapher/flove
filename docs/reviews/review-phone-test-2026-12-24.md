# Review: phone test fixes (PR #54), 2026-12-24

**Scope:** PR #54 "Fix: phone test 2026-12-23 (profile photo, Dev button)", branch `claude/beautiful-clarke-n8tdbd` at `9941fb9`, into `master` at `7b05a71`. 2 commits, 10 files, +34 / -46. It isn't a milestone and doesn't answer an earlier review: it fixes two things from Burak's phone test. Read against M04A (`docs/plan/M04a-solo-testing.md`), D-49, D-50, D-60, `docs/design/04-screens.md` §1 and §5, and compared with PR #50 (M20, `m20-location` at `4dc2bf6`).

Because no profile photo ever got past the first step on a phone, everything behind that step (upload, retry, old picture deleted) now runs on real phones for the first time. It was read too, although the PR didn't change it.

**Method:** reading only, plus the PR's CI result (all green, `dev-pr-54` published) and a trial merge with `m20-location`. No Gradle build (the Android SDK host is blocked in the review environment), no phone, no server.

**Counts:** 0 critical, 1 high, 4 medium, 3 low.

## 1. What is good

- **The photo fix is right, and complete.** `BitmapFactory` returns no bitmap when it is only asked for the size. The old line read that as "can't open the file", so every photo was refused, in Settings and in set-up, since M04. The new code only stops when the file can't be opened, or has no size.
- Memories and letters are not affected: `MemoryImages.kt:91-93` never looked at that return value, and no other code in the app decodes this way.
- The new test fails with the old code. Robolectric returns a bitmap where a phone returns none, which is why the old tests were green; the test puts the phone's behaviour back.
- Removing the button is clean: no unused strings, imports or colours are left, English and German were changed together, and the Settings way in was already there and tested.
- No backend change, no Room change, no new dependency, no secret or personal data in the diff.

## 2. Findings

### High

**H1. A tester who has never been paired can no longer reach DevTools, so the test partner can't be created for a new account.**
D-320 and step 5 of the phone test script say that an unpaired tester opens Settings with the gear on the Pairing screen. That is only true for somebody who was paired before.
- Set-up has four steps, and the fourth ("Pair") is the pairing pane inside set-up, without a gear (`OnboardingScreen.kt:373-390`).
- `onboarding_step` becomes 4 (done) only when a pairing succeeds (`accept_invite`, last version in `20261221100000_review_part_b.sql:74`). The app itself never goes past 3 (`OnboardingViewModel.kt`, `coerceAtMost(OnboardingSteps.PAIR)`).
- Below 4, `routeSignedIn` always gives `AppStartState.Onboarding` (`AppStart.kt:111`). The Pairing screen with the gear (`PairingHost`) comes only after an unpairing.

So a new tester account stands on "Pair" with no way to Settings, and creating a test partner to pair with is the bot's first job (M04A, D-49). It also hits an account that was deleted and signed up again. Only dev builds are affected, and accounts that are or were paired are fine. The way round is pairing with Flove B by code.

Fix (recommended): the same gear on set-up's Pair step, opening the same Settings without the couple's parts. It also gives everybody on that step a way to sign out, change the language or delete the account, which they don't have today. Because every new user sees that gear, it's Burak's call. The smaller version shows the gear only to testers in dev builds.

### Medium

**M1. A photo upload that is interrupted at the wrong moment never finishes, and the app says "This photo is saved already".**
`AvatarUploader.upload` first uploads the file, then points the profile at it (`AvatarUploads.kt:140-146`). Its comment says a retry overwrites the file, but `uploadAvatar` sends `upsert = false` (`SupabaseDataSources.kt:345`). If the connection drops after the file arrived (the answer is lost, or the profile update fails), every retry is refused by the storage because the file exists. That error becomes `Unknown`, which is retried until the 8 attempts are used up, and then the photo is given up without a word. The picker screen keeps saying it is saved.
Fix: `upsert = true` for avatars; the storage policies for it exist since M04 (`avatars_update_own`). The memory photo upload has the same gap after a lost answer (`SupabaseDataSources.kt:371`, `MemoryPhotoUploader.kt`, whose journal keeps the path), with the same one-word fix and policy. Letters make a new path on every try and are fine. The fake storage never refuses a second upload, so no test shows it.

**M2. Settings → Developer can do nothing at all, and it is now the only way in.**
The row shows when the profile stored on the phone says "tester" (`SettingsViewModel.kt:95`). The overlay opens only when the server has also just said so (`if (!state.isTester) return`, `DevToolsOverlay.kt`). Offline at start, with the server down, or without the `environment = dev` row on the server, a tap does nothing and says nothing. DevTools also holds the logs and the app info, which are most useful exactly then. The request isn't forgotten either: `open` stays true, so DevTools can appear by itself later, for example after Android ended and restored the app.
Fix: open DevTools on the tap for a profile that is a tester. App info, logs and the gallery work without the server; the test partner page says why it isn't available (no connection, or "not allowed: see section E of the setup") and has "Try again". Signing out still closes everything.

**M3. The number D-320 is already used on PR #50.**
On `m20-location`, D-320 is "Always share location", and D-318 to D-330 are all taken. The trial merge has exactly one conflict, in `decisions.md`, and afterwards two different decisions would be called D-320, with references to both in `04-screens.md` and `PROGRESS.md`.
Fix: renumber the one in this PR to **D-340** (#50 is the bigger one and refers to its numbers in many files; D-331 to D-339 stay free for its review fixes).

**M4. The install note is wrong for the phones as they are now.**
The description says to uninstall "if an *older* `dev-pr-50` build is on the phone". In fact **every** current `dev-pr-50` build is a problem: it uses database version 15 and `dev-pr-54` has 14, and there is no way down (`FloveDatabase.kt:283`). Depending on the build numbers the phone refuses the install (54 is build 304, the newest 50 is 313), or installs it and Flove crashes at the start. The same goes for the next `v0.1.n` release from `master`: it has a higher build number, so it does install over `dev-pr-50`, and then crashes.
Fix: don't install `dev-pr-54`. Merge this PR first, merge `master` into `m20-location`, and test both on the next `dev-pr-50`, which installs over the one on the phone. Say so in the description and in `PROGRESS.md`.

### Low

- **L1. The guides still send you to the button that is gone.** `docs/setup/testing-alone.md:17` ("the small Dev button at the top right") and its last section ("open Dev → Test partner"), `docs/plan/M04a-solo-testing.md` §3 and phone test steps 4 and 7, the comments in `DevToolsEntry.kt:11` ("a small button") and `TestPartnerUiState` ("and its button"). D-49, D-50 and D-60 have no "Replaced by" line, as D-95 does.
- **L2. When a profile photo can't be read, nothing says why.** `prepareAndQueue` swallows every error (`AvatarUploads.kt:82`), which helped this bug to live since M04; the memory pipeline logs the kind of error. A picture whose rotation tag can't be read is refused here, while memories simply use it as it is (`MemoryImages.kt:100-106`).
- **L3. No test opens DevTools.** `SettingsViewModelsTest` checks that the row calls `open()`, with a fake. Nothing checks that the real overlay then shows DevTools, and with the button gone that is the only path.

## 3. With PR #50 (M20)

- **Merge #54 first**, once H1 and the mediums are fixed, then merge `master` into `m20-location`. The only conflict is `decisions.md` (keep both sides); code, strings and `testing-alone.md` merge by themselves.
- **#50's phone test script uses the button** ("Dev → Premium" in step 1, "Dev → Test partner" in step 15). After the merge it has to say Us → Settings → Developer. Step 15 gets longer too: the partner "comes closer with every tap", and each look at the map now means leaving DevTools and Settings and going back to the map.
- The Room versions don't clash: this PR has no Room change.
- `PROGRESS.md` plans a day start of 04:00 "for new and existing couples" after M20. When that is built, couples who chose their own time in Settings should keep it.

## 4. Not checked

- A phone: that a real photo from the gallery now goes through on the S7 and on Android 13 and later (cloud photos too), and how long a large photo takes there. The screen shows no progress while it is being prepared.
- The storage's answer to a second upload of the same file (M1) was read from the code and the Supabase rules, not tried.
- The crash in M4 follows from how Room works without a migration down; it wasn't reproduced.

## 5. Ready to merge?

Not yet, but close. The photo fix itself is safe to ship. H1 and M3 should be fixed first; the rest is small enough to go into the same push. The prompt is `docs/prompts/fix-review-phone-test-2026-12-24.md`.
