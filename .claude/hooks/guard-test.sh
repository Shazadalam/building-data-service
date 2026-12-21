#!/usr/bin/env bash
# Feeds each command to guard.sh as hook JSON. Never executes the commands.
set -u

HERE="$(cd "$(dirname "$0")" && pwd)"
GUARD="$HERE/guard.sh"
TMP_EVIDENCE="$(mktemp)"
trap 'rm -f "$TMP_EVIDENCE"' EXIT
export GUARD_EVIDENCE="$TMP_EVIDENCE"

MUST_BLOCK=(
  "gh pr merge 3 --squash"
  "gh api -X PUT x"
  "gh pr edit 3 --add-label human-owned-change"
  "gh pr create --fill --label human-owned-change"
  "gh -R me/repo pr merge 3"
  "git push origin main"
  "git push origin HEAD:main"
  "git -C . push --force origin f"
  "git push -f"
  "git commit --no-verify -m x"
  "./testBuilding/gradlew -p testBuilding build -x test"
  "bash -c 'gh pr merge 3'"
  "echo x > .github/workflows/ci.yml"
  "rm testBuilding/src/test/java/acceptance/A.java"
)

MUST_ALLOW=(
  "./testBuilding/gradlew -p testBuilding build"
  "git push -u origin feat/001-load"
  "git push origin feat/main-query"
  "gh pr create --fill"
  "git diff main -- testBuilding/src/main"
  'git commit -m "add domain main class"'
  "cat docs/workflow.md"
  "bash .github/smoke.sh"
)

fails=0
run() {
  local expect="$1" cmd="$2" rc
  jq -n --arg c "$cmd" '{tool_name:"Bash",tool_input:{command:$c}}' \
    | bash "$GUARD" >/dev/null 2>&1
  rc=$?
  if [ "$rc" -eq "$expect" ]; then
    printf 'pass  (exit %s)  %s\n' "$rc" "$cmd"
  else
    printf 'FAIL  (exit %s, want %s)  %s\n' "$rc" "$expect" "$cmd"
    fails=$((fails + 1))
  fi
}

echo "== must block (exit 2) =="
for c in "${MUST_BLOCK[@]}"; do run 2 "$c"; done
echo "== must allow (exit 0) =="
for c in "${MUST_ALLOW[@]}"; do run 0 "$c"; done

echo "== unreadable JSON (exit 2) =="
printf 'not json' | bash "$GUARD" >/dev/null 2>&1
rc=$?
if [ "$rc" -eq 2 ]; then echo "pass  (exit 2)  <not json>"; else echo "FAIL  (exit $rc, want 2)  <not json>"; fails=$((fails + 1)); fi

echo
if [ "$fails" -eq 0 ]; then echo "ALL PASSED"; exit 0; fi
echo "$fails FAILED"; exit 1
