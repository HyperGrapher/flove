# Before you start: what Burak sets up

Claude Code builds and tests everything it can on its own. A few things need **your** accounts, keys or clicks, because they create accounts, cost money or hold secrets. This file lists them in the order the milestones need them. Each section says which milestone needs it first; you only need **A and B** before the first prompt.

Rules for all secrets:
- Secrets go in **GitHub → HyperGrapher/flove → Settings → Secrets and variables → Actions → New repository secret**, or in the Supabase dashboard. Never in the repo (it is public), never in a chat, issue or PR comment.
- Claude Code never sees secret values. CI reads them at build time.
- If a milestone needs a section you haven't done yet, Claude Code does everything else and writes in the PR what is blocked.

| Section | What | Needed before |
|---|---|---|
| [A](#a-release-keystore-secrets) | Release keystore secrets | M00 (first prompt) |
| [B](#b-claude-code-environment-and-repo-access) | Claude Code environment + repo access | M00 (first prompt) |
| [P](#p-your-phones) | Phones: install APKs from GitHub | first dev APK |
| [C](#c-supabase-dev-project) | Supabase `flove-dev` project + 5 secrets | M02 |
| [D](#d-google-sign-in-and-supabase-auth-settings) | Google sign-in + Supabase auth settings | M03 |
| [E](#e-mark-both-accounts-as-testers) | Mark both accounts as testers | M04A (after you signed up) |
| [F](#f-firebase-push) | Firebase push + 3 secrets + 2 Vault secrets | M07 |
| [G](#g-art-images) | Explore and games backgrounds (any time from M14, optional), then the other generated images | M14–M16, M19 |
| [H](#h-maps-nothing-to-do) | Maps: nothing to do (no key) | — |
| [I](#i-music-spotify-and-youtube) | Spotify keys and dashboard, YouTube key, logo files | M21B (M21A works without), M21C |
| [J](#j-play-console-and-production) | Play Console + production Supabase | M23 |
| [K](#k-play-billing) | Subscription products + service account | M24 |

---

## A. Release keystore secrets

**Why:** every dev APK must be signed with the same key, or Android refuses to install the next one over the old one (you would lose app data each time). Google sign-in (section D) also needs this key's SHA-1. Without these secrets CI still builds, but with a throw-away debug key: fine for M00 to see the pipeline work, not for daily use.

This is the same setup as phone-webcam. You can make a **new** key for Flove (recommended: one key per app) the same way you did there.

1. On your PC you need `keytool` (comes with any JDK, for example Temurin 21, or Android Studio's `jbr\bin\keytool.exe`).
2. Create the keystore (pick two strong passwords and store them in your password manager):
   ```
   keytool -genkeypair -v -keystore flove-release.jks -alias flove -keyalg RSA -keysize 4096 -validity 10000
   ```
   Keep `flove-release.jks` and the passwords safe and backed up (password manager + an offline copy). **If you lose it, you can never update the app with the same identity.** Do not put it in any repo or cloud folder that Claude can read.
3. Encode it as base64 (Windows PowerShell, in the folder with the file):
   ```
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("flove-release.jks")) | Set-Content -NoNewline flove-release.b64.txt
   ```
   (macOS/Linux: `base64 -w0 flove-release.jks > flove-release.b64.txt`.)
4. Add four repository secrets:

   | Secret | Value |
   |---|---|
   | `ANDROID_KEYSTORE_BASE64` | the whole content of `flove-release.b64.txt` |
   | `ANDROID_KEYSTORE_PASSWORD` | keystore password |
   | `ANDROID_KEY_ALIAS` | `flove` |
   | `ANDROID_KEY_PASSWORD` | key password (same as the keystore password if you pressed Enter at that prompt) |

5. Delete `flove-release.b64.txt` afterwards.
6. Note the key's SHA-1 for section D and F (you'll paste it into Google Cloud and Firebase):
   ```
   keytool -list -v -keystore flove-release.jks -alias flove
   ```
   Copy the line `SHA1: AB:CD:...`.

## B. Claude Code environment and repo access

**Why:** Claude Code builds the app in a cloud sandbox. By default that sandbox can't download the Android SDK (Google's download server isn't on the default network list), so it can't compile or run tests. One custom environment fixes that for every session.

Follow `docs/setup/claude-code-environment.md`. In short:
1. Claude Code on the web → environment selector → **Add environment** (or edit the one you use for Flove).
2. Network access: **Custom**, keep the defaults, and add the domains listed there (`dl.google.com`, `maven.google.com`, and the others in that file). Or pick **Full** if you prefer simplicity over a tight list.
3. Environment variables: `ANDROID_HOME=/opt/android-sdk` and `ANDROID_SDK_ROOT=/opt/android-sdk`.
4. Setup script: paste the script from that file. It installs the Android command-line tools and accepts the SDK licences.
5. Repo access: Claude Code must be able to push to **HyperGrapher/flove** and open PRs. If you connected GitHub for phone-webcam through the Claude GitHub App, open github.com → Settings → Applications → Claude → Configure, and make sure `flove` is included (or "All repositories").

Optional but useful: **GitHub → flove → Settings → Branches → add a rule for `master`**: require a pull request before merging. Then nothing reaches `master` without your merge. (Do this after the planning docs are on `master`, which they already are.)

GitHub Actions: nothing to change. The workflows ask for exactly the permissions they need (publish a release, comment on the PR). If you ever restricted Actions for your account, make sure Actions are allowed for this repo (Settings → Actions → General → "Allow all actions").

## P. Your phones

To install dev APKs from GitHub on Android 8 (your S7 Edge) and newer phones:
1. Open the PR on GitHub in the phone's browser (or the **Releases** page; dev builds are pre-releases named `dev-pr-N`). The bot comment on each PR has the APK link.
2. Download `Flove-dev-pr-N.apk`. Android asks to allow installs from the browser: **Settings → Apps → (your browser) → Install unknown apps → allow**. On the S7 Edge this setting is per app, exactly like this.
3. Tap the downloaded file → Install. Later builds install over it ("Update") as long as section A is done.

Play Protect may warn about an unknown developer; that is normal for apps outside Play ("Install anyway").

## C. Supabase dev project

**Needed before M02.** Supabase holds accounts, data, photos and server logic. The free plan is enough for the two of you.

1. Create a Supabase account (sign up at supabase.com with GitHub is easiest) and an organisation (Free plan).
2. **New project**: name `flove-dev`, a strong database password (save it), region **Central EU (Frankfurt)**.
3. Add five repository secrets:

   | Secret | Where to find it |
   |---|---|
   | `SUPABASE_URL` | Project Settings → Data API → Project URL (`https://<ref>.supabase.co`) |
   | `SUPABASE_PUBLISHABLE_KEY` | Project Settings → API Keys → **Publishable key** (`sb_publishable_...`). Not the secret key. |
   | `SUPABASE_PROJECT_REF` | the `<ref>` part of the URL |
   | `SUPABASE_DB_PASSWORD` | the database password from step 2 |
   | `SUPABASE_ACCESS_TOKEN` | Account (top right) → Access Tokens → Generate new token, name `flove-ci` |

4. That's all. CI applies the database schema to `flove-dev` whenever a PR changes `supabase/` (see `docs/design/11-ci-cd.md`). Claude Code also runs its own local copy of Supabase for tests, so it never needs these values.

Good to know: the built-in Supabase email sender is limited to a few emails per hour. That's enough for two testers; if sign-up codes stop arriving, wait an hour or set up custom SMTP later (Authentication → Emails → SMTP).

## D. Google sign-in and Supabase auth settings

**Needed before M03.** Email sign-in works without this; "Continue with Google" needs it.

**Google Cloud** (console.cloud.google.com, same Google account you'll use for Firebase):
1. Create a project `flove`.
2. **APIs & Services → OAuth consent screen** (Google Auth Platform → Branding/Audience): app name "Flove", your email as support and developer contact, user type **External**, publishing status **Testing**. Under Audience → Test users, add your Gmail and your girlfriend's.
3. **Clients → Create client → Web application**, name `flove-web`. No redirect URIs needed. Copy the **Client ID** and **Client secret**.
4. **Clients → Create client → Android**, name `flove-android`, package `com.hypergrapher.flove`, SHA-1 from section A step 6. (Nothing to copy; Google matches the app by package + signature.)
5. Repository secret `GOOGLE_WEB_CLIENT_ID` = the **Web** client ID from step 3 (it ends in `.apps.googleusercontent.com`). The app needs the web one, not the Android one.

**Supabase** (`flove-dev` dashboard):
1. Authentication → Sign In / Providers → **Google**: enable, paste the Web client ID and client secret. Leave "Skip nonce checks" **off**.
2. Authentication → Sign In / Providers → **Email**: enabled, "Confirm email" **on**. Email OTP length **6**.
3. Authentication → Emails → Templates: the app uses 6-digit codes, not links. Edit these templates so they show the code:
   - **Confirm signup**: subject "Your Flove code", body e.g.
     ```
     <h2>Welcome to Flove</h2>
     <p>Your code is <strong>{{ .Token }}</strong>. It expires in one hour.</p>
     <p>Dein Code ist <strong>{{ .Token }}</strong>.</p>
     ```
   - **Reset password**: same idea with "Your password reset code is {{ .Token }}".
   - **Magic link**: same as Confirm signup (used when re-sending a code).
4. Authentication → URL Configuration: Site URL `flove://auth`. (Links aren't used, but Supabase needs a value.)

Once the app is on Google Play (M23), add Play's app-signing SHA-1 to the Android client too (section J).

**Flove B (optional, for testing alone):** to use Google sign-in in the second dev app, add one more Android OAuth client for package `com.hypergrapher.flove.b` with the same SHA-1, and set the repository variable `FLOVE_B_GOOGLE` to `true`. See `docs/setup/testing-alone.md`. Email sign-in in Flove B needs nothing.

**Minimum password length (review L7):** in the Supabase dashboard open Authentication, then Sign In / Providers, Email, and set **Minimum password length** to 8. `supabase/config.toml` already says 8 for local runs; the hosted project has to be changed by hand.

## E. Mark both accounts as testers

**Needed from M04A onward**, after you signed up in the app. Testers get the **Test partner** screen (`docs/setup/testing-alone.md`) and, from M06, the "Test premium" switch (Settings → Developer, or DevTools before M17) so you can try every premium feature before billing exists. Only the database owner can set this; the app can't.

Supabase → SQL Editor → New query:
```sql
update public.profiles
set is_tester = true
where id in (
  select id from auth.users
  where email in ('your-email@example.com', 'her-email@example.com')
);
```
Replace the two emails, run it. It should say "2 rows" (one row if you only list your own account; for testing alone, your own account is enough).

**Also once, on the dev project only (needed from the review fix PR, `fix-review-2026-12-17`):** the tester and bot functions refuse to run unless the database says it is a dev environment. A migration never sets this, so a production project can never have it by accident. Run it once in the same SQL editor:
```sql
insert into private.settings (key, value) values ('environment', 'dev')
on conflict (key) do update set value = excluded.value;
```
Until you run it, DevTools (Settings → Developer), Test partner and the test premium switch stop working (the server answers FORBIDDEN). Never run it on the production project (M23).

Testing on one phone: see `docs/setup/testing-alone.md` (Flove B, the test partner, when you need a real second phone).

## F. Firebase push

**Needed before M07.** Firebase is used only to deliver push notifications.

1. console.firebase.google.com → **Add project** → choose the existing Google Cloud project `flove` from section D (keeps everything in one place). Google Analytics: off.
2. **Add app → Android**: package `com.hypergrapher.flove`, nickname Flove, SHA-1 from section A. Download `google-services.json`.
3. **Flove B (optional, for testing alone):** also add a second Android app with package `com.hypergrapher.flove.b`, nickname Flove B, same SHA-1, and download `google-services.json` again; it then contains both apps. Without this, push in Flove B shows "not configured" (`docs/setup/testing-alone.md`).
   Repository secret `GOOGLE_SERVICES_JSON` = the whole content of `google-services.json` (open it in a text editor, copy all).
4. Project settings → **Service accounts** → Firebase Admin SDK → **Generate new private key** → a JSON file downloads. Repository secret `FCM_SERVICE_ACCOUNT_JSON` = its whole content. Then delete the file from your Downloads.
5. Make a random string of 40+ letters and digits (your password manager's generator is fine). Repository secret `PUSH_HOOK_SECRET` = that string. It lets the database call the push function securely.
6. Supabase → SQL Editor, run (replace both values):
   ```sql
   select vault.create_secret('https://<ref>.supabase.co', 'project_url');
   select vault.create_secret('<the same string as PUSH_HOOK_SECRET>', 'push_hook_secret');
   ```
7. Re-run the latest "Supabase" workflow on the open PR (Actions → Supabase → Re-run) or just push again; it copies the two Firebase/hook secrets into the Supabase function settings.

## G. Art images

**Explore and games backgrounds (optional, any time from M14).** `art/README.md` → "Explore and games backgrounds" lists the background images for game types, decks and the Explore cards, with a prompt, size and file name each. Text sits on top of them, so each prompt keeps a calm, dark area. Until a file exists the app draws a code-made placeholder of the same size (gradient and the type's animated mark), so nothing waits for you. When you add images, put them in `art/generated/` and the next Explore PR (or any PR you ask) converts them.

**Needed for M19** (earlier milestones use placeholders). `art/README.md` lists the remaining images with a prompt and a file name each. Generate them with any image tool you like, save the PNGs in `art/generated/` with those names, and commit them (or attach them to the M19 PR and ask Claude Code to add them). If you'd rather not, say so in the M19 prompt and Claude Code keeps the clean vector placeholders.

## H. Maps: nothing to do

The map in M20 uses MapLibre with free OpenFreeMap tiles: no Google Cloud project, no billing account, no API key, no secret. Location and places use Play services on the phone, also free and keyless. If you created a `MAPS_API_KEY` repository secret earlier, you can delete it; nothing reads it after M20 (decision D-268).

## I. Music: Spotify and YouTube

**M21A works without any of this**: every song then asks for its name. The keys make names fill in, and M21B (search) and M21C (playing) need them. Hum it (M21D) needs nothing.

### I1. Spotify

You already have a client id and a client secret. Spotify allows one such app per developer, so use that one.

**For M21A and M21B:**
1. Repository secrets `SPOTIFY_CLIENT_ID` and `SPOTIFY_CLIENT_SECRET`. If they are only in the old app's settings (Convex), copy them over from the Spotify dashboard. Never paste them into a chat, an issue or a PR.
2. The Spotify account that owns the dashboard app needs **Spotify Premium**. Without it Spotify may refuse the requests.
3. After adding the secrets, re-run the latest **Supabase** workflow on the open PR (Actions → Supabase → Re-run), or choose Run workflow once the milestone is on `master`. It hands them to the server function.

**For M21C (playing), in developer.spotify.com → Dashboard → your app → Settings:**
4. If the page lists APIs or SDKs to tick, tick **Android** too (next to Web API).
5. Android packages: add `com.hypergrapher.flove` with the SHA-1 of section A step 6. For Flove B add `com.hypergrapher.flove.b` with the same SHA-1.
6. Redirect URIs: add `flove://spotify`.
7. **User Management:** add the name and the Spotify email address of each person who will connect Spotify in Flove (yours too if it isn't the owner's). Up to five people.

These keys are for our own testing only. Spotify calls them personal and non-commercial, so the Play release runs without them (`docs/design/14-music.md` §3). More would need a registered business and Spotify's approval.

### I2. YouTube

1. console.cloud.google.com, project `flove` → **APIs & Services → Library** → "YouTube Data API v3" → Enable. Google shows its terms there; accepting them is yours to do. The free amounts below are enough.
2. **Credentials → Create credentials → API key.** Name it `flove-youtube`. Under **API restrictions** choose "Restrict key" and tick only YouTube Data API v3. Leave Application restrictions at "None": the key is used by our server, never by the app.
3. Repository secret `YOUTUBE_API_KEY`, then run the workflow **Supabase** once, as above.

The free daily amount is 10,000 lookups and 100 searches for the whole app.

### I3. Official logos (before artwork is shown)

Spotify and YouTube want their own logo next to their artwork, in the original file. Download Spotify's logo from its design guidelines page and YouTube's from its branding guidelines page (both linked in `docs/design/14-music.md` §9), read the conditions there, and put the files in `art/brand/`. Until then Flove shows its own drawn covers everywhere.

### I4. Check once

The test features ask the database whether it is the dev project. The SQL for it is in section E ("Also once, on the dev project only"). If the Test partner works for you, it is done.

## J. Play Console and production

**Needed for M23.** Steps Claude Code will spell out in the M23 PR; the parts only you can do:
1. Google Play Console developer account (one-time registration fee, identity verification).
2. Create the app "Flove" (`com.hypergrapher.flove`), opt in to **Play App Signing**, upload the first bundle when the M23 PR asks. Add Play's **app signing key SHA-1** (Setup → App signing) to the Google Cloud Android OAuth client (section D) and to Firebase (section F), or Google sign-in fails on Play installs.
3. Internal testing track: add your and your girlfriend's Google accounts as testers.
4. A second Supabase project `flove-prod` (same steps as C), with its own secrets named `PROD_SUPABASE_*` in a GitHub **environment** called `production` (Settings → Environments → New environment → add yourself as required reviewer). Repeat the D (auth settings) and F step 6 (Vault) for prod.
5. A contact email for the privacy policy and account deletion page; GitHub Pages enabled for the repo (Settings → Pages → Deploy from branch `master`, folder `/docs`), or another place you choose.
6. Play service account for uploads: Google Cloud → IAM → Service accounts → create `play-publisher`, JSON key → repository secret `PLAY_SERVICE_ACCOUNT_JSON`; in Play Console → Users and permissions → invite that service account email with release permissions for Flove.

## K. Play billing

**Needed for M24 (last).** In Play Console → Monetize → Subscriptions: create `flove_premium` with base plans `monthly` and `yearly` (and a free-trial offer if you want one), set prices; add both test accounts as **license testers** (Settings → License testing). Give the `play-publisher` service account "View financial data" and "Manage orders and subscriptions". For real-time updates: Google Cloud Pub/Sub topic `play-billing`, grant `google-play-developer-notifications@system.gserviceaccount.com` publisher rights, and enter the topic in Play Console → Monetization setup. The M24 PR lists the exact URL for the push subscription.
