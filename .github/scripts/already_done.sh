#!/usr/bin/env bash
# What an earlier run already did for the files of this commit (release.yml, job meta; D-341). Writes:
#   apk_files  fingerprint of every file the APKs are built from
#   apk_kept   true when the PR's published dev APKs were built from the same files
#   checked    true on master when the merged PR passed the full checks on exactly these files
# Anything unclear counts as "not done": the run then does the work.
set -uo pipefail
out="${GITHUB_OUTPUT:-/dev/stdout}"
kept=false
checked=false

# Tests and their screenshots are not in the APK; docs, content and supabase are outside these folders.
files=$(git ls-tree -r HEAD -- app core feature widget build-logic gradle build.gradle.kts settings.gradle.kts gradle.properties \
  .github/workflows/android.yml | grep -vE '/(src/test|src/androidTest|screenshots)/' | sha256sum | cut -c1-40)

if [ "${GITHUB_RUN_ATTEMPT:-1}" != 1 ]; then
  : # "Re-run all jobs" does everything again, for example after a secret or a repository variable changed.
elif [ "$GITHUB_EVENT_NAME" = "pull_request" ]; then
  release=$(gh release view "$TAG" --repo "$GITHUB_REPOSITORY" --json body,assets \
    --jq 'select(([.assets[].name] | length) == 2) | .body' 2> /dev/null || true)
  if [[ "$release" == *"<!-- apk-files:$files -->"* ]]; then kept=true; fi
elif [ "$GITHUB_EVENT_NAME" = "push" ] && git rev-parse -q --verify 'HEAD^2' > /dev/null; then
  # The merge added nothing to the PR's own files, so its last full run checked this very tree.
  if [ "$(git rev-parse 'HEAD^{tree}')" = "$(git rev-parse 'HEAD^2^{tree}')" ]; then
    head=$(git rev-parse 'HEAD^2')
    runs=$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/release.yml/runs?head_sha=$head&event=pull_request&status=success" \
      --jq '.workflow_runs[].id' 2> /dev/null || true)
    for run in $runs; do
      # "ci" in the step's name is the full scope; a tests-only run says "affected".
      full=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$run/jobs?per_page=100" \
        --jq '[.jobs[].steps[]? | select(.name == "Checks (lint, ci)" and .conclusion == "success")] | length' 2> /dev/null || echo 0)
      if [ "${full:-0}" -gt 0 ]; then checked=true; fi
    done
  fi
fi

{
  echo "apk_files=$files"
  echo "apk_kept=$kept"
  echo "checked=$checked"
} >> "$out"
echo "APK files: $files, APKs kept: $kept, already checked: $checked"
