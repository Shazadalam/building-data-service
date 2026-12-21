#!/usr/bin/env bash
# Start the boot jar on port 8081, wait up to 60s for /actuator/health = UP.
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PORT=8081
URL="http://localhost:${PORT}/actuator/health"
LOG="$(mktemp)"

JAR="$(ls "$ROOT"/testBuilding/build/libs/*.jar 2>/dev/null | grep -v -- '-plain\.jar$' | head -n 1)"
if [ -z "$JAR" ]; then
  echo "smoke: no boot jar in testBuilding/build/libs (run bootJar first)" >&2
  exit 1
fi

echo "smoke: starting $JAR on port $PORT"
java -jar "$JAR" --server.port="$PORT" >"$LOG" 2>&1 &
PID=$!

cleanup() {
  if kill -0 "$PID" 2>/dev/null; then
    kill "$PID" 2>/dev/null
    for _ in $(seq 1 10); do kill -0 "$PID" 2>/dev/null || break; sleep 1; done
    kill -9 "$PID" 2>/dev/null
  fi
  rm -f "$LOG"
}
trap cleanup EXIT

fail() {
  echo "smoke: FAIL - $1" >&2
  echo "----- last 30 log lines -----" >&2
  tail -n 30 "$LOG" >&2
  exit 1
}

for _ in $(seq 1 60); do
  if ! kill -0 "$PID" 2>/dev/null; then
    fail "app exited before becoming healthy"
  fi
  if curl -fsS "$URL" 2>/dev/null | grep -q '"status":"UP"'; then
    echo "smoke: PASS - $URL is UP"
    exit 0
  fi
  sleep 1
done

fail "not healthy after 60 seconds"
