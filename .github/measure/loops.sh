#!/usr/bin/env bash
# The coding agent's loop: a warm checkout, one edit, then the command it runs. $1 = before | after, $2 = module
git config user.email m@example.com; git config user.name m
t() { local name="$1"; shift; local s=$(date +%s); "$@" > /tmp/out.txt 2>&1; local rc=$?; echo "LOOP $WHEN $MOD | $(( $(date +%s) - s ))s rc=$rc | $name | $* | $(grep -E 'actionable' /tmp/out.txt)"; [ $rc = 0 ] || grep -E 'FAILED|went wrong|e: ' -A3 /tmp/out.txt | head -20; }
WHEN=$1; MOD=$2
case $MOD in
  feature/explore) F=feature/explore/src/main/kotlin/com/hypergrapher/flove/feature/explore/ExploreViewModel.kt; ONE='*ExploreSmall*';;
  feature/home) F=$(ls feature/home/src/main/kotlin/com/hypergrapher/flove/feature/home/*ViewModel.kt | head -1); ONE='*HomeViewModel*';;
  core/data) F=$(ls core/data/src/main/kotlin/com/hypergrapher/flove/core/data/*.kt | head -1); ONE='';;
  core/designsystem) F=core/designsystem/src/main/kotlin/com/hypergrapher/flove/core/designsystem/Cards.kt; ONE='';;
esac
test -f "$F" || { echo "no file $F"; exit 1; }
A="-Pflove.affectedBase=HEAD"; if [ $WHEN = before ]; then CHECK=affectedCheck; else CHECK=quickCheck; fi
G=:${MOD/\//:}
t "warm up" ./gradlew affectedCheck -Pflove.affected=all --continue
t "warm up 2" ./gradlew $CHECK $A --continue
t "nothing changed" ./gradlew $CHECK $A
for i in 1 2 3; do
  if [ $i = 1 ]; then printf '\ninternal val measured = listOf("1")\n' >> "$F"; else sed -i "s/^internal val measured = .*/internal val measured = listOf(\"$i\", \"b\")/" "$F"; fi
  t "edit $i: module tests" ./gradlew $G:testDebugUnitTest
  t "edit $i: before a push" ./gradlew $CHECK $A
done
if [ -n "$ONE" ] && [ $WHEN = after ]; then
  sed -i "s/^internal val measured = .*/internal val measured = listOf(\"9\", \"b\")/" "$F"
  t "one test class" ./gradlew $G:testDebugUnitTest --tests "$ONE"
fi
