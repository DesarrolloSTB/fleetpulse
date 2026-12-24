#!/usr/bin/env node
// Drives the Quito route like the GS10G tracker, over TCP (FTW-246). See README.md.
import { setTimeout as wait } from "node:timers/promises";
import { parseArgs } from "node:util";
import { connectTracker } from "./gt06.mjs";
import { ECUADOR_ROUTE } from "./quito-route.mjs";

const { values } = parseArgs({
  options: {
    host: { type: "string", default: "localhost" },
    port: { type: "string", default: "5023" },
    imei: { type: "string", default: "000000000043002" },
    "interval-ms": { type: "string", default: "2000" },
    battery: { type: "string", default: "6" },
    unplugged: { type: "boolean", default: false },
  },
});
const device = { powered: !values.unplugged, battery: Number(values.battery) };

const tracker = await connectTracker(values.host, Number(values.port), values.imei);
tracker.status({ ignition: true, ...device });
for (const point of ECUADOR_ROUTE) {
  tracker.location({ at: new Date(), lat: point.lat, lon: point.lon, speedKmh: point.speedKmh, course: point.bearing });
  console.log(`${point.speedKmh} km/h, ${point.label}`);
  await wait(Number(values["interval-ms"]));
}
tracker.status({ ignition: false, ...device });
tracker.end();
console.log("Parked.");
