#!/usr/bin/env bash
# Run from the base checkout. Use BioBuzz's field and drivetrain with the local planner.
set -euo pipefail
field=${1:-../biobuzz}
mode=${2:-full}
case "$mode" in
  fast|full) ;;
  *) echo "Expected fast or full, got $mode" >&2; exit 1 ;;
esac
team=TeamCode/src/main/java/org/firstinspires/ftc/teamcode
classpath=$(cat "$field/TeamCode/build/exports/.export-classpath")
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
find "$team/auto" -name '*.java' -print > "$work/sources"
javac -proc:none -cp "$classpath" -d "$work" "$field/$team/utils/WeaverConfig.java" "$field/$team/utils/pedro/Constants.java" @"$work/sources" tools/planner/PlannerBenchmark.java
for clearance in 1 2; do
  java -Xmx1g -cp "$work:$classpath" org.firstinspires.ftc.teamcode.auto.utils.PlannerBenchmark "$clearance" "$mode"
done
