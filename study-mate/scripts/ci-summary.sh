#!/usr/bin/env bash
# AI-generated (Claude Code), reviewed by Ziyue Fang. See README "AI Documentation".
#
# Summarizes the reports that `./mvnw -Ppostgres-api verify` writes under target/
# into one Markdown file: test totals per suite, Checkstyle and PMD violation
# counts, and JaCoCo branch coverage. CI runs it after every build; run it
# locally from study-mate/ after a verify to get the same summary.
#
# Usage: scripts/ci-summary.sh [output-file]   (default: stdout)

set -uo pipefail

OUT="${1:-/dev/stdout}"
TARGET="target"

# Sums tests/failures/errors/skipped over every TEST-*.xml in a reports directory.
suite_totals() {
  local dir="$1"
  if ! ls "$dir"/TEST-*.xml >/dev/null 2>&1; then
    echo "not run"
    return
  fi
  awk '
    /<testsuite / {
      for (i = 1; i <= NF; i++) {
        split($i, kv, "=")
        gsub(/[">]/, "", kv[2])
        if (kv[1] == "tests") t += kv[2]
        if (kv[1] == "failures") f += kv[2]
        if (kv[1] == "errors") e += kv[2]
        if (kv[1] == "skipped") s += kv[2]
      }
      c++
    }
    END { printf "%d tests in %d classes, %d failures, %d errors, %d skipped", t, c, f, e, s }
  ' "$dir"/TEST-*.xml
}

count_matches() {
  local file="$1" pattern="$2"
  if [[ -f "$file" ]]; then
    echo "$(grep -o "$pattern" "$file" | wc -l | tr -d ' ') violations"
  else
    echo "report missing"
  fi
}

branch_coverage() {
  local csv="$TARGET/site/jacoco/jacoco.csv"
  if [[ ! -f "$csv" ]]; then
    echo "report missing"
    return
  fi
  awk -F, 'NR > 1 { missed += $6; covered += $7 }
    END { total = missed + covered
          if (total == 0) { print "no branches"; exit }
          printf "%.2f%% (%d of %d branches)", 100 * covered / total, covered, total }' "$csv"
}

{
  echo "# StudyMate CI summary"
  echo
  echo "| Item | Value |"
  echo "|---|---|"
  echo "| Commit | \`${GITHUB_SHA:-$(git rev-parse HEAD 2>/dev/null)}\` |"
  echo "| Ref | \`${GITHUB_REF_NAME:-$(git rev-parse --abbrev-ref HEAD 2>/dev/null)}\` |"
  if [[ -n "${GITHUB_RUN_ID:-}" ]]; then
    echo "| Run | ${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID} |"
  fi
  echo "| Date (UTC) | $(date -u '+%Y-%m-%d %H:%M') |"
  echo
  echo "| Check | Tool | Result |"
  echo "|---|---|---|"
  echo "| Style | Checkstyle (google_checks.xml, warnings fail the build) | $(count_matches "$TARGET/checkstyle-result.xml" '<error ') |"
  echo "| Static analysis | PMD (maven-pmd-plugin default rule set) | $(count_matches "$TARGET/pmd.xml" '<violation ') |"
  echo "| Unit, API, class and H2 integration tests | JUnit 5 via Surefire | $(suite_totals "$TARGET/surefire-reports") |"
  echo "| PostgreSQL API integration tests | JUnit 5 via Failsafe | $(suite_totals "$TARGET/failsafe-reports") |"
  echo "| Branch coverage | JaCoCo | $(branch_coverage) |"
} >"$OUT"
