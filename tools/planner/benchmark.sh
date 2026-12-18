#!/usr/bin/env bash
# Run from the base checkout. Use BioBuzz's field and drivetrain with the local planner.
set -euo pipefail
field=${1:-../biobuzz}
mode=${2:-full}
case "$mode" in
  fast|full|cache) ;;
  *) echo "Expected fast, full or cache, got $mode" >&2; exit 1 ;;
esac
team=TeamCode/src/main/java/org/firstinspires/ftc/teamcode
classpath=$(cat "$field/TeamCode/build/exports/.export-classpath")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
find "$team/auto" -name '*.java' -print > "$work/sources"
javac -proc:none -cp "$classpath" -d "$work" "$field/$team/utils/WeaverConfig.java" "$field/$team/utils/pedro/Constants.java" @"$work/sources" tools/planner/PlannerBenchmark.java
if [[ "$mode" == cache ]]; then
  fixture="$work/fixture"
  mkdir "$fixture"
  javac -proc:none -cp "$work:$classpath" -d "$fixture" tools/planner/CacheAuto.java
  check_cache() {
    local version=$1 red=$2 reused=$3
    echo "$version" > "$work/version"
    java -Dred="$red" -cp "$fixture:$work:$classpath" org.firstinspires.ftc.teamcode.auto.utils.OptimizeAutoPaths "$fixture" "$work/out.properties" "$work/version" | tee "$work/result"
    grep -q "Reused $reused routes" "$work/result"
    test "$(grep -c '^pose-' "$work/out.properties")" = 2
    if grep -q fallback "$work/out.properties"; then exit 1; fi
  }
  check_cache 1 50 0
  check_cache 1 50 2
  check_cache 1 51 1
  check_cache 2 51 0
  exit 0
fi
for clearance in 1 2; do
  java -Xmx1g -cp "$work:$classpath" org.firstinspires.ftc.teamcode.auto.utils.PlannerBenchmark "$clearance" "$mode"
done
