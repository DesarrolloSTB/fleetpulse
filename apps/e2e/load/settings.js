import http from "k6/http";
import { check } from "k6";

function targetUrl(name, value) {
  const match = /^(https?):\/\/([^/:?#]+)(:\d+)?(?:\/.*)?$/i.exec(value || "");
  const host = match?.[2].toLowerCase();
  if (!match || !(
    host === "localhost" ||
    host === "127.0.0.1" ||
    (!match[3] && match[1].toLowerCase() === "https" &&
      ["qa.fleetpulse.systems", "grupo1qa.programacionwebuce.net"].includes(host))
  )) throw new Error(`${name} must use localhost or a QA host`);
  return value.replace(/\/+$/, "");
}

export const baseUrl = targetUrl("BASE_URL", __ENV.BASE_URL);
export const apiUrl = `${baseUrl}/api`;
export const full = __ENV.SIZE === "full";
if (__ENV.SIZE && !["smoke", "full"].includes(__ENV.SIZE)) {
  throw new Error("SIZE must be smoke or full");
}
export const duration = __ENV.DURATION || (full ? "5m" : "30s");

export function integer(name, fallback) {
  const value = Number(__ENV[name] || fallback);
  if (!Number.isSafeInteger(value) || value < 1) throw new Error(`${name} must be a positive integer`);
  return value;
}

function required(name) {
  const value = __ENV[name];
  if (!value) throw new Error(`${name} is required`);
  return value;
}

export function login() {
  // Local compose serves Keycloak at :8080 with no /auth prefix; QA uses /auth.
  const fallback = /^https?:\/\/(localhost|127\.0\.0\.1)/i.test(baseUrl)
    ? baseUrl.replace(/^([^:]+:\/\/[^/:]+)(:\d+)?/, "$1:8080")
    : `${baseUrl}/auth`;
  const keycloakUrl = targetUrl("KEYCLOAK_URL", __ENV.KEYCLOAK_URL || fallback);
  const response = http.post(
    `${keycloakUrl}/realms/fleetpulse/protocol/openid-connect/token`,
    {
      grant_type: "password",
      client_id: required("OIDC_CLIENT_ID"),
      username: required("USERNAME"),
      password: required("PASSWORD"),
    },
    { tags: { name: "keycloak_login" } },
  );
  if (!check(response, { "login returns an access token": (r) => r.status === 200 && !!r.json("access_token") })) {
    throw new Error(`Keycloak login failed with HTTP ${response.status}`);
  }
  return response.json("access_token");
}

export function handleSummary(data) {
  return {
    "k6-summary.json": JSON.stringify(data, null, 2),
    stdout: "k6 summary saved to k6-summary.json\n",
  };
}

export function firstVehicleId(token) {
  const response = http.get(`${apiUrl}/v1/vehicles`, {
    headers: { Authorization: `Bearer ${token}` },
    tags: { name: "GET /api/v1/vehicles" },
  });
  if (!check(response, { "vehicle list returns 200": (r) => r.status === 200 })) {
    throw new Error(`Vehicle list failed with HTTP ${response.status}`);
  }
  const vehicles = response.json();
  if (!Array.isArray(vehicles) || !vehicles[0]?.id) throw new Error("The test user needs an accessible vehicle");
  return vehicles[0].id;
}
