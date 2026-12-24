import { WebSocket } from "k6/websockets";
import { Rate, Trend } from "k6/metrics";
import { full, integer, login, firstVehicleId, baseUrl, handleSummary } from "./settings.js";

export { handleSummary };

const clients = integer("WS_CLIENTS", full ? 1000 : 1);
const sessionMs = integer("WS_SESSION_MS", full ? 300_000 : 30_000);
const connectDuration = new Trend("ws_connect_duration", true);
const connectFailed = new Rate("ws_connect_failed");
const positionsReceived = new Rate("ws_positions_received");

export const options = {
  scenarios: {
    live: {
      executor: "per-vu-iterations",
      vus: clients,
      iterations: 1,
      maxDuration: `${Math.ceil(sessionMs / 1000 + 15)}s`,
    },
  },
  thresholds: {
    ws_connect_duration: ["p(95)<300"],
    ws_connect_failed: ["rate<0.01"],
    ws_positions_received: ["rate>0.99"],
  },
};

export function setup() {
  const token = login();
  return { token, vehicleId: firstVehicleId(token) };
}

export default function ({ token, vehicleId }) {
  const started = Date.now();
  let connectionRecorded = false;
  let positionRecorded = false;
  let received = false;

  function recordConnection(success) {
    if (connectionRecorded) return;
    connectionRecorded = true;
    connectFailed.add(success ? 0 : 1);
    if (success) connectDuration.add(Date.now() - started);
  }

  function recordPosition() {
    if (positionRecorded) return;
    positionRecorded = true;
    positionsReceived.add(received ? 1 : 0);
  }

  const url = `${baseUrl.replace(/^http/, "ws")}/ws`;
  const socket = new WebSocket(url);
  let heartbeat;
  socket.addEventListener("open", () => {
    socket.send(`CONNECT\naccept-version:1.2\nheart-beat:10000,10000\nAuthorization:Bearer ${token}\n\n\0`);
    heartbeat = setInterval(() => socket.send("\n"), 10_000);
  });
  socket.addEventListener("message", (event) => {
    const frame = String(event.data);
    if (frame.startsWith("CONNECTED")) {
      recordConnection(true);
      socket.send(`SUBSCRIBE\nid:load-${__VU}\ndestination:/topic/vehicle.${vehicleId}.position\nack:auto\n\n\0`);
    } else if (frame.startsWith("MESSAGE")) {
      received = true;
    } else if (frame.startsWith("ERROR")) {
      recordConnection(false);
      socket.close();
    }
  });
  socket.addEventListener("error", () => {
    recordConnection(false);
    recordPosition();
    socket.close();
  });
  socket.addEventListener("close", () => {
    recordConnection(false);
    recordPosition();
    if (heartbeat) clearInterval(heartbeat);
  });
  setTimeout(() => {
    recordPosition();
    socket.close();
  }, sessionMs);
}
