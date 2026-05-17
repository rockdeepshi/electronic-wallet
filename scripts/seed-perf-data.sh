#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/.env}"
COMPOSE_FILE="$ROOT_DIR/docker/docker-compose.yml"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing .env file: $ENV_FILE" >&2
  echo "Create it from .env.example before seeding perf data." >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a

BASE_URL="${BASE_URL:-http://localhost:${SERVER_PORT:-8080}}"
PERF_USER_A="${PERF_USER_A:-perfuser_a}"
PERF_PASS_A="${PERF_PASS_A:-PerfTest@1234}"
PERF_USER_B="${PERF_USER_B:-perfuser_b}"
PERF_PASS_B="${PERF_PASS_B:-PerfTest@1234}"
PERF_INITIAL_BALANCE="${PERF_INITIAL_BALANCE:-1000000.00}"

compose() {
  if command -v docker-compose >/dev/null 2>&1; then
    docker-compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" "$@"
  else
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" "$@"
  fi
}

wait_for_app() {
  echo "Waiting for app health at $BASE_URL/actuator/health ..."
  for _ in $(seq 1 60); do
    if curl -fsS "$BASE_URL/actuator/health" | grep -q '"status":"UP"'; then
      echo "App is healthy."
      return 0
    fi
    sleep 2
  done

  echo "App did not become healthy in time." >&2
  exit 1
}

json_escape() {
  python3 -c 'import json,sys; print(json.dumps(sys.argv[1]))' "$1"
}

register_user() {
  local username="$1"
  local password="$2"
  local username_json password_json status
  username_json="$(json_escape "$username")"
  password_json="$(json_escape "$password")"

  status="$(curl -sS -o /dev/null -w '%{http_code}' \
    -X POST "$BASE_URL/api/auth/register" \
    -H 'Content-Type: application/json' \
    --data "{\"username\":${username_json},\"password\":${password_json}}" || true)"

  case "$status" in
    200|201)
      echo "Registered perf user: $username"
      ;;
    400|409)
      echo "Perf user already exists or registration conflict tolerated: $username"
      ;;
    *)
      echo "Failed to register $username, HTTP status=$status" >&2
      exit 1
      ;;
  esac
}

sql_escape() {
  printf "%s" "$1" | sed "s/'/''/g"
}

mysql_exec() {
  local db_password_var="MYSQL_PASSWORD"
  compose exec -T \
    -e MYSQL_PWD="${!db_password_var:?db password must be set}" \
    mysql mysql \
    -u"${MYSQL_USER:?MYSQL_USER must be set}" \
    "${MYSQL_DATABASE:?MYSQL_DATABASE must be set}" \
    -N -B -e "$1"
}

shell_export() {
  local key="$1"
  local value="$2"
  printf 'export %s=%q\n' "$key" "$value"
}

wait_for_app
register_user "$PERF_USER_A" "$PERF_PASS_A"
register_user "$PERF_USER_B" "$PERF_PASS_B"

USER_A_SQL="$(sql_escape "$PERF_USER_A")"
USER_B_SQL="$(sql_escape "$PERF_USER_B")"

mysql_exec "
INSERT INTO accounts (user_id, balance, currency)
SELECT u.id, 0.00, 'CNY'
FROM users u
WHERE u.username = '$USER_A_SQL'
  AND NOT EXISTS (SELECT 1 FROM accounts a WHERE a.user_id = u.id);

INSERT INTO accounts (user_id, balance, currency)
SELECT u.id, 0.00, 'CNY'
FROM users u
WHERE u.username = '$USER_B_SQL'
  AND NOT EXISTS (SELECT 1 FROM accounts a WHERE a.user_id = u.id);

UPDATE accounts a
JOIN users u ON a.user_id = u.id
SET a.balance = $PERF_INITIAL_BALANCE
WHERE u.username = '$USER_A_SQL';

UPDATE accounts a
JOIN users u ON a.user_id = u.id
SET a.balance = 0.00
WHERE u.username = '$USER_B_SQL';
"

FROM_ACCOUNT_ID="$(mysql_exec "SELECT a.id FROM accounts a JOIN users u ON a.user_id = u.id WHERE u.username = '$USER_A_SQL' LIMIT 1;")"
TO_ACCOUNT_ID="$(mysql_exec "SELECT a.id FROM accounts a JOIN users u ON a.user_id = u.id WHERE u.username = '$USER_B_SQL' LIMIT 1;")"

if [[ -z "$FROM_ACCOUNT_ID" || -z "$TO_ACCOUNT_ID" ]]; then
  echo "Failed to resolve perf account IDs." >&2
  exit 1
fi

mkdir -p "$ROOT_DIR/target"
{
  shell_export BASE_URL "$BASE_URL"
  shell_export PERF_USER_A "$PERF_USER_A"
  shell_export PERF_PASS_A "$PERF_PASS_A"
  shell_export PERF_USER_B "$PERF_USER_B"
  shell_export PERF_PASS_B "$PERF_PASS_B"
  shell_export PERF_FROM_ACCOUNT_ID "$FROM_ACCOUNT_ID"
  shell_export PERF_TO_ACCOUNT_ID "$TO_ACCOUNT_ID"
} > "$ROOT_DIR/target/perf.env"

echo "Perf seed data is ready:"
echo "  sender   $PERF_USER_A account_id=$FROM_ACCOUNT_ID balance=$PERF_INITIAL_BALANCE"
echo "  receiver $PERF_USER_B account_id=$TO_ACCOUNT_ID balance=0.00"
echo "Wrote shell exports to target/perf.env"
echo
echo "Run k6 with:"
echo "  set -a && source target/perf.env && set +a"
echo "  k6 run perf/01-smoke.js"
