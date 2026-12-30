#!/usr/bin/env bash
set -Eeuo pipefail

ENDPOINT="${FLOCI_ENDPOINT:-http://keycloak:4566}"
REGION="${AWS_REGION:-us-east-1}"
API_NAME="${FLOCI_API_NAME:-fleetpulse-local}"
PINNED_API_ID="${FLOCI_API_ID:-fleetpulse}"
JWT_ISSUER="${JWT_ISSUER:-http://127.0.0.1:8080/realms/fleetpulse}"
CORE_API_URI="${CORE_API_URI:-http://core-api:8081}"
GPS_GATEWAY_URI="${GPS_GATEWAY_URI:-http://gps-gateway:8082}"
ASSISTANT_URI="${ASSISTANT_URI:-http://assistant:8080}"

echo "Waiting for Floci at ${ENDPOINT}..."
READY=0
for i in $(seq 1 30); do
  if aws apigatewayv2 get-apis --endpoint-url "${ENDPOINT}" --region "${REGION}" >/dev/null 2>&1; then
    READY=1
    break
  fi
  sleep 1
done

if [[ "${READY}" -ne 1 ]]; then
  echo "Floci did not become ready at ${ENDPOINT} within 30 seconds." >&2
  exit 1
fi

EXISTING_ID="$(aws apigatewayv2 get-apis \
  --endpoint-url "${ENDPOINT}" \
  --region "${REGION}" \
  --query "Items[?Name=='${API_NAME}'].ApiId | [0]" \
  --output text)"

if [[ -n "${EXISTING_ID}" && "${EXISTING_ID}" != "None" ]]; then
  echo "HTTP API '${API_NAME}' already exists (${EXISTING_ID})."
  exit 0
fi

echo "Creating HTTP API '${API_NAME}' (id '${PINNED_API_ID}')..."
CORS_CONFIG='{
  "AllowOrigins": ["http://localhost:4321", "http://localhost:5173", "http://localhost:5174"],
  "AllowMethods": ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
  "AllowHeaders": ["Authorization", "Content-Type", "Accept", "X-Request-Id", "X-Tracker-Token"],
  "ExposeHeaders": ["X-Request-Id"],
  "AllowCredentials": true,
  "MaxAge": 3600
}'

API_ID="$(aws apigatewayv2 create-api \
  --name "${API_NAME}" \
  --protocol-type HTTP \
  --tags "{\"floci:override-id\":\"${PINNED_API_ID}\"}" \
  --cors-configuration "${CORS_CONFIG}" \
  --endpoint-url "${ENDPOINT}" \
  --region "${REGION}" \
  --query "ApiId" \
  --output text)"

# A half-created API would look complete on the next run, so remove it if a later step fails.
trap 'aws apigatewayv2 delete-api --api-id "${API_ID}" --endpoint-url "${ENDPOINT}" --region "${REGION}"' ERR

echo "Creating JWT authorizer for issuer ${JWT_ISSUER}..."
JWT_CONFIG="{\"Issuer\":\"${JWT_ISSUER}\",\"Audience\":[\"fleetpulse-web\",\"fleetpulse-app\",\"fleetpulse-postman\",\"fleetpulse-scheduler\"]}"

AUTHORIZER_ID="$(aws apigatewayv2 create-authorizer \
  --api-id "${API_ID}" \
  --name "keycloak-jwt" \
  --authorizer-type JWT \
  --identity-source '$request.header.Authorization' \
  --jwt-configuration "${JWT_CONFIG}" \
  --endpoint-url "${ENDPOINT}" \
  --region "${REGION}" \
  --query "AuthorizerId" \
  --output text)"

create_integration() {
  local uri="$1"
  aws apigatewayv2 create-integration \
    --api-id "${API_ID}" \
    --integration-type HTTP_PROXY \
    --integration-method ANY \
    --integration-uri "${uri}" \
    --payload-format-version "1.0" \
    --request-parameters '{"overwrite:path":"$request.path"}' \
    --endpoint-url "${ENDPOINT}" \
    --region "${REGION}" \
    --query "IntegrationId" \
    --output text
}

echo "Creating HTTP_PROXY integrations..."
CORE_INTEGRATION_ID="$(create_integration "${CORE_API_URI}")"
GPS_INTEGRATION_ID="$(create_integration "${GPS_GATEWAY_URI}")"
ASSISTANT_INTEGRATION_ID="$(create_integration "${ASSISTANT_URI}")"

create_public_route() {
  local route_key="$1"
  local integration_id="$2"
  aws apigatewayv2 create-route \
    --api-id "${API_ID}" \
    --route-key "${route_key}" \
    --target "integrations/${integration_id}" \
    --endpoint-url "${ENDPOINT}" \
    --region "${REGION}" >/dev/null
}

create_jwt_route() {
  local route_key="$1"
  local integration_id="$2"
  aws apigatewayv2 create-route \
    --api-id "${API_ID}" \
    --route-key "${route_key}" \
    --authorization-type JWT \
    --authorizer-id "${AUTHORIZER_ID}" \
    --target "integrations/${integration_id}" \
    --endpoint-url "${ENDPOINT}" \
    --region "${REGION}" >/dev/null
}

# Explicit HTTP methods are used instead of ANY so OPTIONS preflights are not matched by a route
# and are answered directly by API Gateway's CORS configuration (HTTP 204).
# /ws is intentionally omitted: HTTP APIs do not carry WebSocket connections.
echo "Creating public routes..."
create_public_route "GET /api/osmand" "${GPS_INTEGRATION_ID}"
create_public_route "POST /api/osmand" "${GPS_INTEGRATION_ID}"
create_public_route "GET /api/osmand/{proxy+}" "${GPS_INTEGRATION_ID}"
create_public_route "POST /api/osmand/{proxy+}" "${GPS_INTEGRATION_ID}"
create_public_route "POST /api/v1/tracker/{proxy+}" "${GPS_INTEGRATION_ID}"

create_public_route "GET /api/docs" "${CORE_INTEGRATION_ID}"
create_public_route "GET /api/docs/{proxy+}" "${CORE_INTEGRATION_ID}"
create_public_route "GET /api/v1/plans" "${CORE_INTEGRATION_ID}"
create_public_route "POST /api/v1/signup" "${CORE_INTEGRATION_ID}"
create_public_route "POST /api/v1/webhooks/payments" "${CORE_INTEGRATION_ID}"
create_public_route "GET /api/public/{proxy+}" "${CORE_INTEGRATION_ID}"
create_public_route "GET /api/positions" "${CORE_INTEGRATION_ID}"
create_public_route "POST /api/positions" "${CORE_INTEGRATION_ID}"

echo "Creating JWT-protected routes..."
for method in GET POST PUT PATCH DELETE; do
  create_jwt_route "${method} /api/{proxy+}" "${CORE_INTEGRATION_ID}"
  create_jwt_route "${method} /assistant/{proxy+}" "${ASSISTANT_INTEGRATION_ID}"
done

echo "Creating \$default stage with auto-deploy..."
aws apigatewayv2 create-stage \
  --api-id "${API_ID}" \
  --stage-name '$default' \
  --auto-deploy \
  --endpoint-url "${ENDPOINT}" \
  --region "${REGION}" >/dev/null

echo "HTTP API '${API_NAME}' created (${API_ID})."
