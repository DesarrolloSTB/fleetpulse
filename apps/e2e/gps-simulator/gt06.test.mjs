import assert from "node:assert/strict";
import { createServer } from "node:net";
import { test } from "node:test";
import { connectTracker, location, login, status } from "./gt06.mjs";

// The bytes are the examples of docs/specs/FTW-190.md, captured from the real tracker.
const hex = (text) => text.replaceAll(" ", "").toLowerCase();

test("the login has the IMEI in 8 bytes", () => {
  assert.equal(login("350000000000099", 1).toString("hex"), hex("78 78 0D 01 03 50 00 00 00 00 00 99 00 01 D6 F0 0D 0A"));
});

test("the status has the engine, the power and the battery", () => {
  assert.equal(status({ ignition: true, powered: true, battery: 6 }, 4).toString("hex"), hex("78 78 0A 13 06 06 04 11 02 00 04 C5 DE 0D 0A"));
  assert.equal(status({ ignition: false, powered: true, battery: 6 }, 5).toString("hex"), hex("78 78 0A 13 04 06 04 11 02 00 05 E3 EC 0D 0A"));
});

test("the location has the date in UTC, the place, the speed and the course", () => {
  const point = { at: new Date("2026-12-15T03:35:00Z"), lat: -0.180653, lon: -78.467834, speedKmh: 36, course: 49 };
  assert.equal(
    location(point, 13).toString("hex"),
    hex("78 78 1F 12 1A 0C 0F 03 23 00 CD 00 04 F6 37 08 6B 2E F5 24 98 31 02 E4 02 00 01 00 00 01 00 0D 22 7F 0D 0A"),
  );
});

test("a north and east place changes the flags", () => {
  const packet = location({ at: new Date(0), lat: 1, lon: 1, speedKmh: 0, course: 0 }, 1);
  assert.equal(packet.readUInt16BE(20), 0x9400);
});

test("the tracker waits for the answer of the login", async () => {
  const received = [];
  const server = createServer((socket) => {
    socket.once("data", (data) => {
      received.push(data.toString("hex"));
      socket.end(Buffer.from("787805010001d9dc0d0a", "hex"));
    });
  });
  await new Promise((ready) => server.listen(0, "127.0.0.1", ready));
  const tracker = await connectTracker("127.0.0.1", server.address().port, "350000000000099");
  tracker.end();
  server.close();
  assert.deepEqual(received, [hex("78 78 0D 01 03 50 00 00 00 00 00 99 00 01 D6 F0 0D 0A")]);
});

test("a tracker that the server does not know fails", async () => {
  const server = createServer((socket) => socket.once("data", () => socket.end()));
  await new Promise((ready) => server.listen(0, "127.0.0.1", ready));
  await assert.rejects(connectTracker("127.0.0.1", server.address().port, "350000000000088"), /rejected/);
  server.close();
});
