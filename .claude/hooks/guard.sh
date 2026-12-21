#!/usr/bin/env bash
# PreToolUse hook for Bash. Reads hook JSON on stdin.
# Block: reason on stderr, one line in evidence/blocked.tsv, exit 2.
# Allow: exit 0. Unreadable JSON: exit 2.
set -u

ROOT="${CLAUDE_PROJECT_DIR:-$(cd "$(dirname "$0")/../.." && pwd)}"
EVIDENCE="${GUARD_EVIDENCE:-$ROOT/evidence/blocked.tsv}"

input="$(cat)"
if ! cmd="$(printf '%s' "$input" | jq -er '.tool_input.command | strings' 2>/dev/null)"; then
  echo "guard: unreadable hook input (no .tool_input.command)" >&2
  exit 2
fi

block() {
  local reason="$1"
  echo "guard: BLOCKED - $reason" >&2
  mkdir -p "$(dirname "$EVIDENCE")"
  printf '%s\t%s\t%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$reason" \
    "$(printf '%s' "$cmd" | tr '\t\n' '  ')" >>"$EVIDENCE"
  exit 2
}

PROT='(\./)?(\.claude/|\.github/|CLAUDE\.md|docs/workflow\.md|testBuilding/src/test/java/acceptance/)'

# Drop quotes so `bash -c '...'` contents are inspected, then split into segments.
flat="$(printf '%s' "$cmd" | tr -d "\"'" | sed -E 's/(&&|\|\||;|\|)/\n/g')"

while IFS= read -r seg; do
  # trim, then unwrap shell wrappers (repeatedly)
  seg="$(printf '%s' "$seg" | sed -E 's/^[[:space:]]+//; s/[[:space:]]+$//')"
  while [[ "$seg" =~ ^(bash|sh|zsh)[[:space:]]+-c[[:space:]]+(.*)$ || "$seg" =~ ^(eval|exec|command|sudo|env)[[:space:]]+(.*)$ ]]; do
    seg="${BASH_REMATCH[2]}"
  done
  [ -z "$seg" ] && continue

  # Normalise `git -C <dir>` away.
  g="$(printf '%s' "$seg" | sed -E 's/^git([[:space:]]+-C[[:space:]]+[^[:space:]]+)+/git/')"

  # --- GitHub CLI ---
  [[ "$seg" =~ ^gh[[:space:]](.*[[:space:]])?pr[[:space:]]+merge([[:space:]]|$) ]] && block "gh pr merge is not allowed"
  [[ "$seg" =~ ^gh[[:space:]]+api([[:space:]]|$) ]] && block "gh api is not allowed"
  [[ "$seg" =~ ^gh[[:space:]].*human-owned-change ]] && block "only humans may add the human-owned-change label"

  # --- git ---
  if [[ "$g" =~ ^git[[:space:]] ]]; then
    for tok in $g; do
      [ "$tok" = "--no-verify" ] && block "git --no-verify skips hooks"
    done
    if [[ "$g" =~ ^git[[:space:]]+push([[:space:]]|$) ]]; then
      for tok in $g; do
        case "$tok" in
          -f|--force|--force-with-lease*|--force-if-includes|+*) block "force push is not allowed" ;;
          -[a-zA-Z]*f*) [[ "$tok" != --* ]] && block "force push is not allowed" ;;
          main|*:main|refs/heads/main|*:refs/heads/main) block "pushing to main is not allowed" ;;
        esac
      done
    fi
  fi

  # --- Gradle: never skip tests ---
  if [[ "$seg" =~ gradlew|gradle[[:space:]] ]]; then
    [[ "$seg" =~ (^|[[:space:]])(-x|--exclude-task)([[:space:]]+|=)?test([[:space:]]|$) ]] && block "skipping tests is not allowed"
  fi

  # --- writes to human-owned files ---
  [[ "$seg" =~ \>[[:space:]]*$PROT ]] && block "writing to a human-owned file"
  first="${seg%%[[:space:]]*}"
  case "$first" in
    rm|mv|cp|tee|truncate|chmod|chown|ln|unlink|dd|install)
      [[ "$seg" =~ (^|[[:space:]=])$PROT ]] && block "modifying a human-owned file" ;;
    sed|perl)
      [[ "$seg" =~ [[:space:]]-[a-zA-Z]*i && "$seg" =~ (^|[[:space:]])$PROT ]] && block "in-place edit of a human-owned file" ;;
  esac
done <<<"$flat"

exit 0
