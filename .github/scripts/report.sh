#!/usr/bin/env bash
# Posts a build report to the pull request that owns this branch.
#
# Why this exists: this project is developed in a sandbox that cannot reach the storage host that
# serves Actions job logs, so `gh run view --log` cannot be read from there. Pull request comments
# are served by api.github.com, so a comment is the only channel through which a runner can report
# a compile error back to the person who can fix it.
#
# Usage: report.sh <file-with-markdown>
set -euo pipefail

file="${1:?report file required}"
[[ -s "$file" ]] || { echo "empty report, nothing to post"; exit 0; }

if [[ "${REPORT_TO_PR:-false}" != "true" ]]; then
  echo "reporting disabled"
  exit 0
fi

# On a pull_request event GITHUB_REF_NAME is "123/merge", so it must not be used as a branch name.
branch="${GITHUB_HEAD_REF:-${GITHUB_REF_NAME}}"
pr=$(gh pr list --head "$branch" --state open --json number --jq '.[0].number' 2>/dev/null || true)
if [[ -z "${pr:-}" ]]; then
  echo "no open pull request for ${branch}; the report stays in the log"
  exit 0
fi

body="$file"
# Comments cap out around 65k; keep the tail, which is where the errors are.
if [[ $(wc -c < "$body") -gt 60000 ]]; then
  tail -c 60000 "$file" > "$file.tail"
  body="$file.tail"
fi

gh pr comment "$pr" --body-file "$body"
echo "posted report to #$pr"
