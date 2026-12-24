# Claude Code environment for Flove

Claude Code on the web runs each session in a fresh Linux sandbox with your repo checked out. To build an Android app there it needs the Android SDK, which it downloads from Google. This page is the one-time setup (section B of `before-you-start.md`) and explains what Claude Code can and can't do in that sandbox.

## 1. Create the environment

Claude Code (web) → environment selector (next to the repo) → **Add environment** → name it `flove-android`.

### Network access

Choose **Custom** and keep "include default allowed domains" on, then add:

```
dl.google.com
maven.google.com
services.gradle.org
downloads.gradle.org
plugins.gradle.org
plugins-artifacts.gradle.org
repo.maven.apache.org
repo1.maven.org
public.ecr.aws
registry-1.docker.io
auth.docker.io
production.cloudflare.docker.com
deno.land
dl.deno.land
jsr.io
esm.sh
```

Several of these are usually in the default list already; adding them again does no harm. What they're for: Android SDK and Google Maven (`dl.google.com`, `maven.google.com`), Gradle and Maven Central (the `gradle.org` and `maven` ones), the local Supabase stack's Docker images (`public.ecr.aws` and the Docker ones), and Edge Function tests (Deno). If something is still blocked, Claude Code says which host in the PR, and you add it here.

Simpler alternative: **Full** network access. It works with no list, at the cost of a less restricted sandbox.

### Environment variables

```
ANDROID_HOME=/opt/android-sdk
ANDROID_SDK_ROOT=/opt/android-sdk
GRADLE_OPTS=-Dorg.gradle.jvmargs=-Xmx4g -Dorg.gradle.workers.max=4
```

No secrets here. The app builds without Supabase or Google values (it shows "not configured" placeholders), and tests use fakes or a local Supabase.

### Setup script

Paste this. It runs before each session starts and takes about a minute on the first run.

```bash
#!/usr/bin/env bash
set -euo pipefail

SDK=/opt/android-sdk
CMDLINE_TOOLS_ZIP=commandlinetools-linux-13114758_latest.zip   # newer numbers: developer.android.com/studio#command-tools

# Java 21 for Gradle (the image usually has it already)
if ! java -version 2>&1 | grep -q 'version "2[1-9]'; then
  (apt-get update -qq && apt-get install -y -qq openjdk-21-jdk-headless >/dev/null) \
    || echo "WARNING: could not install JDK 21; Gradle needs Java 21"
fi

# Android command-line tools
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  mkdir -p "$SDK/cmdline-tools"
  curl -fsSL -o /tmp/clt.zip "https://dl.google.com/android/repository/$CMDLINE_TOOLS_ZIP"
  unzip -q /tmp/clt.zip -d /tmp/clt
  mv /tmp/clt/cmdline-tools "$SDK/cmdline-tools/latest"
  rm -rf /tmp/clt /tmp/clt.zip
fi

# Licences + platform tools. Gradle downloads the exact platform and
# build-tools versions on the first build (licences are accepted here).
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" --licenses >/dev/null || true
"$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" "platform-tools" >/dev/null
chmod -R a+rwX "$SDK"

# Supabase CLI (for local database tests); skip quietly if unavailable
if ! command -v supabase >/dev/null 2>&1; then
  npm install -g supabase >/dev/null 2>&1 || true
fi
echo "Android SDK ready at $SDK"
```

Then start sessions for the flove repo with this environment selected.

## 2. What Claude Code can do in the sandbox

| Can | How |
|---|---|
| Compile the app and every module | `./gradlew assembleDebug` |
| Run unit tests, ViewModel tests, Room tests | `./gradlew testDebugUnitTest` (Robolectric, no device) |
| **See the UI** | Roborazzi screenshot tests render each screen to PNG on the JVM (Robolectric native graphics), at your S7 Edge's size and a modern phone's size, in English and German. Claude Code opens the PNGs with its Read tool, looks at them like an image, and fixes what's off (spacing, overflow, colours). Details in `docs/design/10-testing.md`. |
| Run lint, detekt, formatting | `./gradlew quickCheck` (the changed modules; before each push), `./gradlew affectedCheck` (also the modules that use them, and lint) or `./gradlew ciCheck` (everything, the same as CI's full run) |
| Test the database | `supabase start` + `supabase db reset` + `supabase test db` (pgTAP) when Docker works in the sandbox; otherwise the CI "Supabase" job runs the same tests on every PR |
| Know whether CI passed | CI posts a comment on the PR with the result, the APK link, failed tests and changed screenshots; Claude Code reads it with `gh api` |

| Can't | What covers it |
|---|---|
| Run an emulator or touch a real phone | Screenshots + unit tests in the sandbox, then **you** test the dev APK using the "Phone test script" in each PR |
| Feel animations, scrolling speed, real push delivery, Google sign-in, camera, GPS | Your phone tests; DevTools screens (M06+) let you trigger pushes and states on demand |
| See secret values | By design. CI injects them at build time |

So Claude Code is not coding blind: it sees every screen as an image and runs hundreds of tests, but the last check, how it feels in your hand, is yours.

## 3. If the sandbox misbehaves

- "SDK location not found": the environment variables aren't set, or the setup script failed (Claude Code can run it manually: it's printed above and in this file).
- "Could not resolve com.android..." or a 403 from a host: a domain is missing from the network list. Claude Code reports the host; add it.
- Out of memory during Gradle: lower `-Xmx4g` to `-Xmx3g` in `GRADLE_OPTS`.
- Gradle is slow on the first build of a session (downloads); later builds in the same session are fast.

## Maven Central mirror

Maven Central answers HTTP 429 for some Robolectric artifacts in the sandbox. The environment's setup script writes `/root/.gradle/init.d/maven-mirror.gradle`, which points Gradle at `maven-central.storage.googleapis.com/maven2` (D-79). It lives outside the repository; CI still uses Maven Central. In a session without it, create both init scripts below before the first build; Burak approved the mirror for every session.

`/root/.gradle/init.d/maven-mirror.gradle`, for the app's build:

```groovy
def mirror = "https://maven-central.storage.googleapis.com/maven2"
def redirect = { repos ->
    repos.all { r ->
        if (r instanceof MavenArtifactRepository && (r.url.toString().startsWith("https://repo.maven.apache.org/maven2") || r.url.toString().startsWith("https://repo1.maven.org/maven2"))) {
            r.url = uri(mirror)
        }
    }
}
beforeSettings { s -> redirect(s.pluginManagement.repositories) }
settingsEvaluated { s -> redirect(s.dependencyResolutionManagement.repositories) }
allprojects { redirect(buildscript.repositories); redirect(repositories) }
```

`/root/.gradle/init.d/maven-mirror-plugins.gradle`, for `build-logic`, which names no plugin repositories (without it: "Could not resolve org.jetbrains.kotlin…", 404 from `repo.maven.apache.org`):

```groovy
// Same mirror as maven-mirror.gradle (D-79), for builds that declare no plugin repositories (build-logic):
// the plugin portal redirects Maven Central artifacts to Maven Central, which answers 404 here.
beforeSettings { s ->
    if (s.pluginManagement.repositories.isEmpty()) {
        s.pluginManagement.repositories {
            maven { url = uri("https://maven-central.storage.googleapis.com/maven2") }
            gradlePluginPortal()
        }
    }
}
```
