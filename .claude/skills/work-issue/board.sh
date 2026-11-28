#!/usr/bin/env bash
# Move an issue on the "Estate SaaS" GitHub project board (user project #11 of yase58).
# usage: .claude/skills/work-issue/board.sh <issue> <Todo|In Progress|Done>
set -euo pipefail
PID=$(gh project view 11 --owner yase58 --format json --jq .id)
ITEM=$(gh project item-list 11 --owner yase58 --limit 200 --format json --jq ".items[]|select(.content.number==$1)|.id")
case "$2" in Todo) O=f75ad846;; "In Progress") O=47fc9ee4;; Done) O=98236657;; esac
gh project item-edit --project-id "$PID" --id "$ITEM" --field-id PVTSSF_lAHOA5Ke9c4BtoogzhrxKXc --single-select-option-id "$O" >/dev/null
echo "#$1 -> $2"
