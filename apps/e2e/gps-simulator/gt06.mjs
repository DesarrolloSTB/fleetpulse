// Packets of the GS10G tracker, as in docs/specs/FTW-190.md.
import { once } from "node:events";
import { connect } from "node:net";

const LOGIN = 0x01;
const LOCATION = 0x12;
const STATUS = 0x13;
const UNITS_PER_DEGREE = 1_800_000;
const FIX = 0x9000;
const WEST = 0x0800;
const NORTH = 0x0400;
/** Mobile network and cell: the server does not use them. */
const CELL = [0x02, 0xe4, 0x02, 0x00, 0x01, 0x00, 0x00, 0x01];

/** CRC-16/X-25. */
function crcOf(bytes) {
  let crc = 0xffff;
  for (const byte of bytes) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit++) crc = crc & 1 ? (crc >> 1) ^ 0x8408 : crc >> 1;
  }
  return crc ^ 0xffff;
}

const uint16 = (value) => [value >> 8, value & 0xff];

function uint32(value) {
  const bytes = Buffer.alloc(4);
  bytes.writeUInt32BE(value);
  return bytes;
}

function packet(type, content, serial) {
  const body = [content.length + 5, type, ...content, ...uint16(serial)];
  return Buffer.from([0x78, 0x78, ...body, ...uint16(crcOf(body)), 0x0d, 0x0a]);
}

export const login = (imei, serial) => packet(LOGIN, Buffer.from(imei.padStart(16, "0"), "hex"), serial);

/** The battery is a level from 0 to 6. */
export const status = ({ ignition, powered, battery }, serial) =>
  packet(STATUS, [(ignition ? 0b010 : 0) | (powered ? 0b100 : 0), battery, 0x04, 0x11, 0x02], serial);

export function location({ at, lat, lon, speedKmh, course }, serial) {
  const date = [at.getUTCFullYear() - 2000, at.getUTCMonth() + 1, at.getUTCDate(), at.getUTCHours(), at.getUTCMinutes(), at.getUTCSeconds()];
  const degrees = (value) => uint32(Math.round(Math.abs(value) * UNITS_PER_DEGREE));
  const flags = FIX | (lat > 0 ? NORTH : 0) | (lon < 0 ? WEST : 0) | (Math.round(course) & 0x3ff);
  return packet(LOCATION, [...date, 0xcd, ...degrees(lat), ...degrees(lon), Math.round(speedKmh), ...uint16(flags), ...CELL], serial);
}

/** Connects like the real tracker. It fails when the server does not know the IMEI. */
export async function connectTracker(host, port, imei) {
  const socket = connect({ host, port });
  let serial = 0;
  await once(socket, "connect");
  socket.write(login(imei, ++serial));
  await Promise.race([
    once(socket, "data"),
    once(socket, "close").then(() => Promise.reject(new Error("The server rejected the tracker"))),
  ]);
  return {
    status: (values) => socket.write(status(values, ++serial)),
    location: (point) => socket.write(location(point, ++serial)),
    end: () => socket.end(),
  };
}
