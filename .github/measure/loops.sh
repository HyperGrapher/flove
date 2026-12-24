#!/usr/bin/env bash
# The coding agent's loop: a warm checkout, one edit, then the command it runs.
git config user.email m@example.com; git config user.name m
t() { local name="$1"; shift; local s=$(date +%s); "$@" > /tmp/out.txt 2>&1; local rc=$?; echo "LOOP $(( $(date +%s) - s ))s rc=$rc | $name | $* | $(grep -E 'actionable' /tmp/out.txt)"; [ $rc = 0 ] || grep -E 'FAILED|went wrong|e: ' /tmp/out.txt | head; }
A="-Pflove.affectedBase=HEAD"
t "warm up: affectedCheck, everything" ./gradlew affectedCheck -Pflove.affected=all --continue
t "warm up: assembleDebug" ./gradlew assembleDebug
t "nothing changed" ./gradlew affectedCheck $A
X=feature/explore/src/main/kotlin/com/hypergrapher/flove/feature/explore
f=$(ls $X/*.kt | head -1)
printf '\nprivate fun measured1() = 1\n' >> "$f"
t "edit in feature/explore: compile" ./gradlew :feature:explore:compileDebugKotlin
t "edit in feature/explore: its tests" ./gradlew :feature:explore:testDebugUnitTest
t "edit in feature/explore: with screenshots" ./gradlew :feature:explore:verifyRoborazziDebug
t "edit in feature/explore: before a push" ./gradlew affectedCheck $A
git commit -qam x
g=$(ls core/data/src/main/kotlin/com/hypergrapher/flove/core/data/*.kt | head -1)
printf '\nprivate fun measured2() = 2\n' >> "$g"
t "edit in core/data (private)" ./gradlew affectedCheck $A
git commit -qam x
h=$(ls core/designsystem/src/main/kotlin/com/hypergrapher/flove/core/designsystem/Cards.kt | head -1)
printf '\nfun measured3() = 3\n' >> "$h"
t "edit in core/designsystem (public)" ./gradlew affectedCheck $A
git commit -qam x
