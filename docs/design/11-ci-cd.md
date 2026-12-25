# CI, dev APKs and releases

Adapted from the phone-webcam repo's `release.yml` + `android.yml` (Android only here, project at the repo root). Workflows live in `.github/workflows/`.

## 1. Workflows

| File | Runs on | Does |
|---|---|---|
| `release.yml` | PR to `master` or to a branch `m21*` (stacked music PRs, D-349; opened, pushed, reopened, closed), push to `master`, manual | Calls `android.yml`; publishes a **pre-release `dev-pr-N`** with `Flove-dev-pr-N.apk` and `Flove-B-dev-pr-N.apk` (Flove B, see M04A) for a PR, or a **release `v0.1.n`** for `master`; posts a PR comment with the result; deletes the dev build when the PR closes. Skips everything until `./gradlew` exists. |
| `android.yml` | Called by `release.yml` | Seven jobs at the same time: **lint** (`ciLint`), four **test** jobs (`ciTest -Pflove.shard=<i>/4`) and two **apk** jobs, one per APK so the two R8 runs don't wait for each other (decode the keystore, write `google-services.json` from a secret, assemble the signed release APK, debug APK if signing secrets are missing, or the Flove B APK with `assemblePartnerB`, same key; upload it). Gradle gets a 6 GB heap on CI. With the `tests-only` label: `affectedLint` and `affectedTest`, no apk job. Gradle cache on every run, PR runs included. A failing job uploads its reports and a summary. |
| `supabase.yml` | PR (deploys only when its base is `master`, D-349) / push touching `supabase/**`, `content/**`, `tools/content/**` | Local database in Docker (`supabase db start` applies every migration): content check, `test db` (pgTAP), `db lint`, Deno tests. Then deploys migrations, functions and function secrets to **flove-dev**. Skips until `supabase/config.toml` exists; deploy skips until secrets exist. |
| `map.yml` | PR touching `core/map/**`, `gradle/libs.versions.toml` or the workflow | The real map on emulated Android 8 and 14 (D-326). Not a required check: it needs the emulator image and the public map server. It tries twice; a red run is looked at, but it does not block a merge. |
| `.github/scripts/junit_failures.py` | Helper | Lists failing tests for the PR comment. |

## 2. The `ciCheck` Gradle task (M00 creates it, D-210 splits it)

A root task that depends on everything CI must check, so the workflow never changes when modules are added:

```
ciLint  = spotlessCheck + detekt (one task per module) + designTokenCheck + :app:partnerBVariantCheck
          + :app:licencesCheck + lintDebug (every module, main code only)
ciTest  = testDebugUnitTest / test (all modules) + verifyRoborazziDebug (modules with screenshots,
          instead of testDebugUnitTest) + stringResourcesCheck (a test in :core:testing)
ciCheck = ciLint + ciTest
```

`affectedLint`, `affectedTest` and `affectedCheck` are the same, but only for the **affected modules**: the modules with a file changed on the branch (committed since it left `origin/master`, uncommitted or new), plus every module that depends on one of them, directly or not (test dependencies included, so a change in `:core:data` reaches every module whose tests use `:core:testing`). A changed `strings.xml` adds `:core:testing` (its string check), without the modules that use it. Formatting, detekt and design tokens always run for the whole repo. Every module is checked when a shared build file changed (`build-logic/`, `gradle/`, `config/`, the root `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`), when git can't compare with the base, or with `-Pflove.affected=all`. `-Pflove.affectedBase=<ref>` changes the base (CI passes `HEAD^1`, the PR's merge parent). The build prints a line `affected: …` that names them.

`quickCheck` is the small one for the coding agent (D-341): formatting, detekt and design tokens (Gradle skips what didn't change), the tests of the changed modules themselves without the modules that use them, and `:app:compileDebugKotlin`.

**Shards.** `-Pflove.shard=2/4` keeps a quarter of the test tasks of `ciTest` or `affectedTest`. The root build deals the modules out by their number of screenshots and test files, heaviest first, so a new module needs no change in the workflow.

Claude Code runs `./gradlew quickCheck` before each step push, and the module's own tests while it works. The full `ciCheck` runs in CI on the final push of a PR (no `tests-only` label) and on every master build, so nothing reaches review or master without it.

### Work that is not repeated (D-341)

- **APKs stay** when a push to a PR changes nothing they are built from (docs, tests, screenshots, database). `meta` compares a fingerprint of the files with the one in the notes of the `dev-pr-N` release. After changing a secret or a repository variable, choose "Re-run all jobs": a re-run always builds them.
- **A merge publishes at once** when the PR's last full run passed on exactly the merged files: the release waits for its two APKs only. The checks still run beside it (`refresh-caches`), because new PRs start from master's caches. If master had moved on, or the PR's last run was `tests-only`, the release waits for the checks as before.
- **Caches:** GitHub keeps 10 GB per repository and drops the entries used longest ago. A run removes the entries it replaced, and closing a PR removes the PR's.
- **Downloads are tried for a minute:** without a cache seven jobs load every library at the same time, and Maven Central answers "429 Too Many Requests". Gradle gives up after three seconds by default; `gradle.properties` makes it wait longer (D-342).

## 3. What Burak gets on his phone

1. Claude Code opens a PR for a milestone.
2. Within about 5 minutes the PR gets a comment: "✅ Build passed" with a link to the pre-release, plus links to the screenshots changed in the PR (the repo is private, so images cannot be embedded).
3. On the phone: open the link, download `Flove-dev-pr-N.apk` (and `Flove-B-dev-pr-N.apk` if you want to be partner B on the same phone, `docs/setup/testing-alone.md`), install (allow "install unknown apps" for the browser once).
4. Every push to the PR replaces the pre-release with a newer APK (same tag). The app updates in place because every build has the same app id and the same signing key.
5. When the PR is merged, `master` builds `v0.1.n` as a normal release, and the dev pre-release is deleted.

**Version codes:** `versionCode = run number of release.yml` (always increasing; `APP_VERSION_CODE`, set for the apk jobs only, so the checks of `:app` come from the cache when nothing changed), `versionName = 0.1.n` or `0.0-dev-prN`. A newer master build always installs over an older PR build and the other way round, because Android compares version codes only. Local builds use versionCode 1 and `0.0-local`.

**Shrinking (R8):** the APKs of a pull request are not shrunk (`FLOVE_SHRINK=false`, D-342): they are built much sooner, are about twice as big and run a little slower. Every master build is shrunk, like the store build. So a problem from shrinking (a class that R8 removes or renames although something looks it up by name) shows only after the merge: a rule that R8 rejects fails the `apk` jobs and no release comes out; anything else shows when the release `v0.1.n` runs on the phone. Try that release once after merging a new library, a widget, a notification or anything that is stored or sent as JSON.

**Signing:** every CI build is a `release` build signed with the release key. If signing secrets are missing, CI falls back to a debug-signed APK and the release notes warn that it cannot update a signed install.

## 4. How Claude Code learns the CI result

A Claude Code web session may not be able to read Actions logs through its network proxy. So:
- `release.yml`'s `report` job writes **one PR comment** (updated in place on every push, marked `<!-- flove-ci-report -->`) with pass/fail, failed Gradle tasks, failing test names with their first message line, and the last 150 log lines. Claude Code reads PR comments with `gh api repos/HyperGrapher/flove/issues/<n>/comments`.
- Claude Code also subscribes to the PR's activity, so CI results and review comments wake it.
- Best practice is still to run `./gradlew quickCheck` and `supabase test db` locally before pushing, so CI rarely finds something new.

## 5. Secrets (GitHub → Settings → Secrets and variables → Actions)

| Secret | Needed from | What |
|---|---|---|
| `ANDROID_KEYSTORE_BASE64` | M00 | Release keystore, base64 encoded |
| `ANDROID_KEYSTORE_PASSWORD` | M00 | Keystore password |
| `ANDROID_KEY_ALIAS` | M00 | Key alias |
| `ANDROID_KEY_PASSWORD` | M00 | Key password |
| `SUPABASE_URL` | M02 | `https://<ref>.supabase.co` of flove-dev |
| `SUPABASE_PUBLISHABLE_KEY` | M02 | Publishable (anon) key of flove-dev. Public by design, protected by RLS, but kept as a secret so the public repo stays clean. |
| `SUPABASE_ACCESS_TOKEN` | M02 | Personal access token for the Supabase CLI (deploys) |
| `SUPABASE_PROJECT_REF` | M02 | flove-dev project ref |
| `SUPABASE_DB_PASSWORD` | M02 | flove-dev database password |
| `GOOGLE_WEB_CLIENT_ID` | M03 | OAuth **Web** client id used by Credential Manager and Supabase |
| `GOOGLE_SERVICES_JSON` | M07 | Contents of `google-services.json` from Firebase |
| `FCM_SERVICE_ACCOUNT_JSON` | M07 | Firebase service account key JSON (stored base64-encoded in the function secret `FCM_SERVICE_ACCOUNT`) |
| `PUSH_HOOK_SECRET` | M07 | A random string; the same value goes into Supabase Vault as `push_hook_secret` |
| `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` | id M21B, secret M21C (M21A uses them when they are there) | Spotify dashboard app. Function secrets; the id also goes into the app from M21B, the secret never |
| `YOUTUBE_API_KEY` | M21C, optional (M21A uses it when it is there) | YouTube Data API v3 key, function secret only |
| `PLAY_SERVICE_ACCOUNT_JSON` | M24 | Play Developer API access |

**Never commit** any of these, a keystore, `google-services.json` or `local.properties`. `.gitignore` covers them (M00). Keep it that way even though the repo is private now.

Local builds read the same values from `local.properties` or environment variables (`FLOVE_SUPABASE_URL` etc.). Missing values compile to empty strings; the app then shows a "Backend not configured" screen rather than crashing.

## 6. Supabase deploys

- PRs from this repo deploy their migrations to `flove-dev` when the Supabase job runs, so the dev APK of that PR has the schema it needs. Consequences: work on **one milestone PR at a time**; never edit a migration file after CI has deployed it (add a new one); destructive changes need a two-step migration.
- `master` pushes deploy the same way (a no-op if the PR already did).
- `flove-prod` (M23) gets its own manual workflow (`workflow_dispatch` with an environment that requires Burak's approval).

## 7. Branches, commits, PRs

- One branch per milestone: `m05-daily-questions`. One PR per milestone into `master`, titled `M05: Daily questions`.
- Commit in meaningful steps (schema, repository, screen, tests, strings), each one building. Conventional prefixes: `feat:`, `fix:`, `test:`, `docs:`, `build:`, `chore:`.
- Push early (a draft PR is fine) so the first dev APK is ready while work continues.
- Squash or merge: Burak merges (Claude Code never merges its own PR).
- Big milestones can be split into `M05a`, `M05b` PRs if a PR would exceed about 3,000 changed lines (screenshots excluded); note the split in `PROGRESS.md`.
