#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
COMPOSE_FILE="${ROOT_DIR}/docker/docker-compose.yml"
ENV_FILE="${ROOT_DIR}/.env"
CONNECTOR_NAME="wallet.outbox.transfer"
TOPIC="wallet.outbox.transfer"

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "Missing ${ENV_FILE}. Copy .env.example to .env and fill required values first." >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "${ENV_FILE}"
set +a

MYSQL_DATABASE="${MYSQL_DATABASE:-wallet_db}"
MYSQL_ROOT_PASSWORD="${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD must be set in .env}"
EVENT_ID="cdc-smoke-$(date +%s)-$RANDOM"
AGGREGATE_ID="smoke-$(date +%s)"
PAYLOAD="{\"eventId\":\"${EVENT_ID}\",\"transactionId\":0,\"fromAccountId\":0,\"toAccountId\":0,\"amount\":0,\"status\":\"COMPLETED\",\"eventType\":\"TRANSFER_COMPLETED\"}"

compose() {
  docker compose -f "${COMPOSE_FILE}" --env-file "${ENV_FILE}" "$@"
}

echo "Starting compose stack and CDC connector..."
compose up -d --build

echo "Waiting for Debezium connector ${CONNECTOR_NAME} to be RUNNING..."
for _ in {1..60}; do
  if compose exec -T debezium curl -sf "http://localhost:8083/connectors/${CONNECTOR_NAME}/status" \
      | grep -q '"state":"RUNNING"'; then
    break
  fi
  sleep 2
done

compose exec -T debezium curl -sf "http://localhost:8083/connectors/${CONNECTOR_NAME}/status" \
  | grep -q '"state":"RUNNING"'

echo "Inserting smoke outbox_event ${EVENT_ID} into MySQL..."
compose exec -T mysql mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" "${MYSQL_DATABASE}" <<SQL
INSERT INTO outbox_event(event_id, aggregate_type, aggregate_id, event_type, payload, status)
VALUES ('${EVENT_ID}', 'TRANSFER', '${AGGREGATE_ID}', 'TRANSFER_COMPLETED', '${PAYLOAD}', 'PENDING');
SQL

echo "Waiting for CDC message on Kafka topic ${TOPIC}..."
OUTPUT="$(compose exec -T kafka kafka-console-consumer \
  --bootstrap-server kafka:29092 \
  --topic "${TOPIC}" \
  --from-beginning \
  --timeout-ms 20000 \
  --property print.key=true \
  --property key.separator=: 2>/dev/null || true)"

if echo "${OUTPUT}" | grep -q "${EVENT_ID}"; then
  echo "CDC smoke passed: ${EVENT_ID} reached Kafka topic ${TOPIC}."
else
  echo "CDC smoke failed: ${EVENT_ID} was not found in Kafka output." >&2
  echo "Kafka output:" >&2
  echo "${OUTPUT}" >&2
  exit 1
fi
