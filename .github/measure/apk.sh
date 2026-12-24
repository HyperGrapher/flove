#!/usr/bin/env bash
t() { local name="$1"; shift; local s=$(date +%s); "$@" > /tmp/out.txt 2>&1; local rc=$?; echo "APK $(( $(date +%s) - s ))s rc=$rc | $name | $* | $(grep -E 'actionable' /tmp/out.txt)"; [ $rc = 0 ] || (grep -A8 -E 'FAILED|went wrong|e: ' /tmp/out.txt | head -40); }
edit() { printf '\nfun measured%s() = %s\n' $1 $1 >> feature/home/src/main/kotlin/com/hypergrapher/flove/feature/home/MapCard.kt; }
case "$1" in
 today)
  t "cold release, no build cache" ./gradlew :app:assembleRelease --no-build-cache --no-configuration-cache --profile
  python3 .github/measure/profile.py
  edit 1; t "release after an edit" ./gradlew :app:assembleRelease --no-configuration-cache --profile; python3 .github/measure/profile.py | grep -A12 'top tasks'
  export GITHUB_RUN_NUMBER=99999; t "release, only another version code" ./gradlew :app:assembleRelease --no-configuration-cache --profile; python3 .github/measure/profile.py | grep -A12 'top tasks';;
 both)
  t "cold, both APKs in one build" ./gradlew :app:assembleRelease :app:assemblePartnerB --no-build-cache --no-configuration-cache --profile
  python3 .github/measure/profile.py
  edit 1; t "both after an edit" ./gradlew :app:assembleRelease :app:assemblePartnerB --no-configuration-cache --profile; python3 .github/measure/profile.py | grep -A12 'top tasks';;
 noopt)
  t "compile first" ./gradlew :app:assembleRelease --no-configuration-cache
  ls -la app/build/outputs/apk/release/*.apk
  echo "-dontoptimize" >> app/proguard-rules.pro
  t "R8 without optimising" ./gradlew :app:assembleRelease --no-configuration-cache --profile; python3 .github/measure/profile.py | grep -A6 'top tasks'; ls -la app/build/outputs/apk/release/*.apk
  sed -i 's/isMinifyEnabled = true/isMinifyEnabled = false/; s/isShrinkResources = true/isShrinkResources = false/' app/build.gradle.kts
  t "no R8" ./gradlew :app:assembleRelease --no-configuration-cache --profile; python3 .github/measure/profile.py | grep -A10 'top tasks'; ls -la app/build/outputs/apk/release/*.apk
  edit 1; t "no R8, after an edit" ./gradlew :app:assembleRelease --no-configuration-cache --profile; python3 .github/measure/profile.py | grep -A10 'top tasks';;
esac
