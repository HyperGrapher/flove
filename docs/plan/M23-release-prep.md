# M23: Release preparation

**Goal:** everything Google Play needs, a production backend, and the app on the Play **internal testing** track for Burak and his girlfriend, while GitHub dev APKs keep working.

**Depends on:** M22. **Branch:** `m23-release-prep`.

## Scope

**In:**
1. **flove-prod Supabase project:** a `supabase-prod.yml` workflow (`workflow_dispatch`, GitHub environment `production` with required reviewer Burak) that pushes migrations and functions to prod; prod secrets as environment secrets (`PROD_SUPABASE_*`). Prod has its own Vault secrets, cron jobs (from migrations), auth settings and email templates (setup section J).
2. **Build flavours:** `dev` (flove-dev backend, app id `com.hypergrapher.flove`, used by GitHub APKs) and `prod` (flove-prod, same app id). Two flavours with the same app id cannot be installed side by side; that is intended: Play installs replace the GitHub install. Alternative if Burak prefers both side by side: `dev` gets `applicationIdSuffix = ".dev"` and its own Firebase app and OAuth client (decide with Burak in the PR; record in decisions).
3. **App Bundle:** `bundleProdRelease` job in a `play.yml` workflow (`workflow_dispatch`) that builds the AAB signed with the **upload key** and uploads it to the internal track with the Play Developer API (Gradle Play Publisher plugin or `r0adkll/upload-google-play`), using `PLAY_SERVICE_ACCOUNT_JSON`.
4. **Play App Signing:** Burak enrolls; Google re-signs. Add the **Play app signing key SHA-1** to the Google OAuth Android client and Firebase (setup section J), or Google sign-in fails on Play installs.
5. **Policies:** privacy policy and terms pages (Markdown in `docs/legal/`, published with GitHub Pages from this repo or as a simple static page), in-app links, account deletion web page URL (Play requires a web link for deletion requests: a GitHub Pages page with instructions and a contact email that Burak chooses), data safety answers drafted in `docs/legal/data-safety.md`, location permission declaration text and a short demo video script (only if places are enabled).
6. **Store listing drafts** in `docs/store/` (EN/DE): title, short and full description, feature list; screenshot set generated from Roborazzi at 1080 × 1920 with a framed style (a dedicated screenshot test class).
7. **https invite links:** `https://<pages-domain>/invite/{code}` redirect page that opens `flove://invite/{code}` or the Play listing; App Links verification is optional (requires `assetlinks.json` on the domain).
8. **Remote config:** `app_config` keys `min_version_code` (force update screen), `places_enabled`, the `music_*` switches.
9. **Music** (`docs/design/14-music.md` §3, §9): read the services' rules again; check on prod that `music_config()` answers off for everything of Spotify and for YouTube search (no `environment` row there), and that the Play build has no Spotify kit; its own YouTube key for prod in the same Google Cloud project; YouTube's terms, Google's privacy policy, artwork loaded from their servers, and the voice recordings of Hum it in the privacy policy and in `data-safety.md`. Spotify's lookup goes on only with Spotify's written yes to showing its songs beside YouTube's.

**Out:** billing (M24), public production release (Burak decides after M24).

## Phone test script

1. Burak installs from the Play internal testing link (uninstall the GitHub build first if signatures differ).
2. Sign in with Google works on the Play build.
3. Pair two new accounts on prod, run through the main loop once.

## Setup by Burak

Section J of `docs/setup/before-you-start.md`: Play Console developer account (one-time fee, his decision), app creation, Play App Signing, internal testers, flove-prod project and secrets, privacy contact email, GitHub Pages enabled.
