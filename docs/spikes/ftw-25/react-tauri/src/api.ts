import type { NewVehicle, Vehicle } from "./types";

// Fake API so the spike runs without the backend (later: core-api through the API gateway).
const db: Vehicle[] = [
  { id: "1", plate: "PBA-1234", model: "Hino 500" },
  { id: "2", plate: "GYE-5521", model: "Chevrolet NPR" },
];
const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

export async function fetchVehicles(): Promise<Vehicle[]> {
  await wait(600);
  return [...db];
}

export async function createVehicle(v: NewVehicle): Promise<Vehicle> {
  await wait(400);
  if (db.some((x) => x.plate === v.plate)) throw new Error(`The plate ${v.plate} already exists`);
  const created = { id: String(db.length + 1), ...v };
  db.push(created);
  return created;
}
