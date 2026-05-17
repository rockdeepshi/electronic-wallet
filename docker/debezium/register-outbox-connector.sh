#!/bin/sh
set -eu

CONNECT_URL="${CONNECT_URL:-http://debezium:8083}"
CONNECTOR_NAME="${DEBEZIUM_CONNECTOR_NAME:-wallet.outbox.transfer}"
MYSQL_DATABASE="${MYSQL_DATABASE:-wallet_db}"
DEBEZIUM_USER="${DEBEZIUM_USER:-debezium}"
DEBEZIUM_PASSWORD="${DEBEZIUM_PASSWORD:-dbz_pass}"
OUTBOX_TOPIC="${OUTBOX_TOPIC:-wallet.outbox.transfer}"

cat > /tmp/outbox-connector-config.json <<EOF
{
  "connector.class": "io.debezium.connector.mysql.MySqlConnector",
  "database.hostname": "mysql",
  "database.port": "3306",
  "database.user": "${DEBEZIUM_USER}",
  "database.password": "${DEBEZIUM_PASSWORD}",
  "database.server.id": "5400",
  "topic.prefix": "wallet_server",
  "database.include.list": "${MYSQL_DATABASE}",
  "table.include.list": "${MYSQL_DATABASE}.outbox_event",
  "schema.history.internal.kafka.bootstrap.servers": "kafka:29092",
  "schema.history.internal.kafka.topic": "schema-changes.wallet",
  "schema.history.internal.store.only.captured.tables.ddl": "true",
  "snapshot.mode": "schema_only",
  "include.schema.changes": "false",
  "tombstones.on.delete": "false",
  "transforms": "outbox",
  "transforms.outbox.type": "io.debezium.transforms.outbox.EventRouter",
  "transforms.outbox.route.topic.replacement": "${OUTBOX_TOPIC}",
  "transforms.outbox.table.fields.additional.placement": "event_type:header:eventType",
  "transforms.outbox.table.field.event.id": "event_id",
  "transforms.outbox.table.field.event.key": "event_id",
  "transforms.outbox.table.field.event.payload": "payload",
  "transforms.outbox.table.field.event.type": "event_type",
  "transforms.outbox.route.by.field": "aggregate_type",
  "key.converter": "org.apache.kafka.connect.storage.StringConverter",
  "value.converter": "org.apache.kafka.connect.storage.StringConverter",
  "database.connectionTimeZone": "UTC"
}
EOF

cat > /tmp/outbox-connector.json <<EOF
{
  "name": "${CONNECTOR_NAME}",
  "config": $(cat /tmp/outbox-connector-config.json)
}
EOF

until curl -sf "${CONNECT_URL}/" >/dev/null; do
  echo "Waiting for Debezium Connect at ${CONNECT_URL} ..."
  sleep 2
done

if curl -sf "${CONNECT_URL}/connectors/${CONNECTOR_NAME}" >/dev/null; then
  echo "Updating Debezium connector ${CONNECTOR_NAME}"
  curl -sf -X PUT \
    "${CONNECT_URL}/connectors/${CONNECTOR_NAME}/config" \
    -H "Content-Type: application/json" \
    --data-binary @/tmp/outbox-connector-config.json
else
  echo "Creating Debezium connector ${CONNECTOR_NAME}"
  curl -sf -X POST \
    "${CONNECT_URL}/connectors" \
    -H "Content-Type: application/json" \
    --data-binary @/tmp/outbox-connector.json
fi

echo "Debezium connector ${CONNECTOR_NAME} is registered."
