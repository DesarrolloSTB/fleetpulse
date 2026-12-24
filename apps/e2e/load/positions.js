import http from "k6/http";
import { check } from "k6";
import { apiUrl, duration, full, integer, handleSummary } from "./settings.js";

export { handleSummary };

const imeis = (__ENV.TRACKER_IMEIS || "").split(",").map((value) => value.trim()).filter(Boolean);
const tokens = (__ENV.TRACKER_TOKENS || "").split(",").map((value) => value.trim()).filter(Boolean);
const rate = integer("POSITIONS_PER_SECOND", full ? 500 : 1);
const preAllocatedVUs = integer("POSITIONS_PRE_ALLOCATED_VUS", full ? 500 : 2);
const maxVUs = integer("POSITIONS_MAX_VUS", full ? 1000 : 5);

if (imeis.length === 0 || imeis.length !== tokens.length) {
  throw new Error("Set matching comma-separated TRACKER_IMEIS and TRACKER_TOKENS");
}
if (rate === 500 && imeis.length < 500) {
  throw new Error("The 500-position profile needs 500 tracker credentials");
}

export const options = {
  scenarios: {
    positions: {
      executor: "constant-arrival-rate",
      rate,
      timeUnit: "1s",
      duration,
      preAllocatedVUs,
      maxVUs,
    },
  },
  thresholds: { http_req_duration: ["p(95)<300"], http_req_failed: ["rate<0.01"] },
};

export default function () {
  const index = (__VU - 1) % imeis.length;
  const offset = __ITER * 0.00001;
  const response = http.post(
    `${apiUrl}/v1/tracker/${encodeURIComponent(imeis[index])}/positions`,
    JSON.stringify([{ lat: -0.18 + offset, lon: -78.47 + offset, recordedAt: new Date().toISOString() }]),
    {
      headers: {
        "Content-Type": "application/json",
        "X-IMEI": imeis[index],
        "X-Tracker-Token": tokens[index],
      },
    },
  );
  check(response, { "tracker position accepted": (r) => r.status === 202 });
}
