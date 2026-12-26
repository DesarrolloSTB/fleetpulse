import http from "k6/http";
import { check, sleep } from "k6";
import { apiUrl, duration, full, integer, login, handleSummary } from "./settings.js";

export { handleSummary };

const vus = integer("API_VUS", full ? 50 : 1);

export const options = {
  scenarios: { reads: { executor: "constant-vus", vus, duration } },
  thresholds: { http_req_duration: ["p(95)<300"], http_req_failed: ["rate<0.01"] },
};

// Stops before the load when the user has no vehicle or the wrong role.
export function setup() {
  const token = login();
  const vehicles = http.get(`${apiUrl}/v1/vehicles`, bearer(token));
  const vehicleId = vehicles.status === 200 ? vehicles.json()[0]?.id : undefined;
  if (!vehicleId) throw new Error(`The test user needs an accessible vehicle (status ${vehicles.status})`);
  return { token, vehicleId };
}

const bearer = (token) => ({ headers: { Authorization: `Bearer ${token}` } });

export default function ({ token, vehicleId }) {
  const params = bearer(token);
  const me = http.get(`${apiUrl}/v1/me`, params);
  check(me, { "GET me returns 200": (r) => r.status === 200 });

  const vehicles = http.get(`${apiUrl}/v1/vehicles`, params);
  check(vehicles, { "GET vehicles returns 200": (r) => r.status === 200 });

  const to = new Date();
  const from = new Date(to.getTime() - 60_000);
  const history = `${apiUrl}/v1/vehicles/${encodeURIComponent(vehicleId)}/history`;
  const query = `from=${encodeURIComponent(from.toISOString())}&to=${encodeURIComponent(to.toISOString())}`;
  const result = http.get(`${history}?${query}`, params);
  check(result, { "GET vehicle history returns 200": (r) => r.status === 200 });

  // Smoke stays under the gateway's 120 requests per fixed 60 s bucket per user.
  if (!full) sleep(5);
}
