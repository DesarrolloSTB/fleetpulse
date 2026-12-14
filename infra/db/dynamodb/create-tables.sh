#!/usr/bin/env bash
set -euo pipefail

ENDPOINT="${DYNAMODB_ENDPOINT:-http://dynamodb:8000}"
REGION="${AWS_REGION:-us-east-1}"
TABLE_NAME="${DYNAMODB_AUDIT_TABLE:-command_audit}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

echo "Waiting for DynamoDB at ${ENDPOINT}..."
for i in $(seq 1 30); do
  if aws dynamodb list-tables --endpoint-url "${ENDPOINT}" --region "${REGION}" >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

if aws dynamodb describe-table --table-name "${TABLE_NAME}" --endpoint-url "${ENDPOINT}" --region "${REGION}" >/dev/null 2>&1; then
  echo "Table '${TABLE_NAME}' already exists."
else
  echo "Creating DynamoDB table '${TABLE_NAME}'..."
  aws dynamodb create-table \
    --cli-input-json "file://${SCRIPT_DIR}/command-audit-table.json" \
    --table-name "${TABLE_NAME}" \
    --endpoint-url "${ENDPOINT}" \
    --region "${REGION}" >/dev/null
  echo "Table '${TABLE_NAME}' created."
fi
