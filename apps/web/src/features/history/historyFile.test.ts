import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { route } from "../trips/tripFixtures";
import { historyFile, historySheets, type History } from "./historyFile";
import { positionKey, type VehicleHistory } from "./sheet";

const at = (day: string, hour: string) => `2026-12-${day}T${hour}:00-05:00`;
const trip = (day: string, more = {}) => ({
  ...route, status: "ARRIVED" as const, driverName: "Carlos", startedAt: at(day, "08:10"), arrivedAt: at(day, "08:52"),
  distanceKm: 11.4, movingMinutes: 31, stoppedMinutes: 11, ...more,
});
const stat = (day: string, more = {}) => ({
  date: `2026-12-${day}`, distanceKm: 20.5, movingMinutes: 60, maxSpeedKmh: 78, alertCount: 0,
  firstStartAt: at(day, "08:00"), lastStopAt: at(day, "09:30"), ...more,
});
const alert = { id: "a", vehicleId: "v", type: "OVER_SPEED" as const, value: "104 km/h", lat: -0.2, lon: -78.5, startedAt: at("21", "08:20"), closedAt: at("21", "08:22") };
const busy: VehicleHistory = {
  plate: "ABC-1234", driver: "Rosa", stats: [stat("21"), stat("22")],
  // The second trip is of Dec 22 in Ecuador, and of Dec 23 in UTC.
  trips: [trip("21"), trip("22", { customerName: null, startedAt: at("22", "23:30"), arrivedAt: null, status: "ACTIVE", distanceKm: null, stoppedMinutes: null })],
  alerts: [alert],
};
const parked: VehicleHistory = { plate: "TUL-0456", driver: null, stats: [], trips: [], alerts: [{ ...alert, startedAt: at("23", "10:00"), closedAt: null, value: null }] };
const history: History = {
  company: "Transportes Andinos", user: "Ana", from: "2026-12-21", to: "2026-12-27", hasTrips: true,
  vehicles: [busy, parked], streets: new Map([[positionKey(alert), "Av. Amazonas"]]), language: "en",
};

const values = (row: unknown[]) => row.map((cell) => (cell as { value?: unknown } | null)?.value);
/** The table of a sheet: its titles and its rows, each cell by its title. */
function table(name: string, from = history) {
  const { data, stickyRowsCount } = historySheets(from).find(({ sheet }) => sheet === name)!;
  const titles = values(data[stickyRowsCount - 1]!) as string[];
  return data.slice(stickyRowsCount).map((row) => Object.fromEntries(values(row).map((value, index) => [titles[index], value])));
}
const add = (rows: Record<string, unknown>[], title: string) => rows.reduce((total, row) => total + (typeof row[title] === "number" ? row[title] : 0), 0);

beforeEach(() => { vi.useFakeTimers({ now: Date.parse(at("27", "18:00")), toFake: ["Date"] }); });
afterEach(() => { vi.useRealTimers(); });

it("says what each vehicle did, and which one did not move", () => {
  expect(table("Summary")).toEqual([
    { Vehicle: "ABC-1234", Driver: "Carlos", "Mon 21": 1, "Tue 22": 1, "Wed 23": 0, "Thu 24": 0, "Fri 25": 0, "Sat 26": 0, "Sun 27": 0,
      Trips: 2, "Without customer": 1, km: 41, "Hours moving": 120 / 1440, "Days without use": 5, Alerts: 1 },
    { Vehicle: "TUL-0456", Driver: "Not available", "Mon 21": 0, "Tue 22": 0, "Wed 23": 0, "Thu 24": 0, "Fri 25": 0, "Sat 26": 0, "Sun 27": 0,
      Trips: 0, "Without customer": 0, km: "Not available", "Hours moving": "Not available", "Days without use": 7, Alerts: 1 },
    expect.objectContaining({ Vehicle: "Total", Trips: 2, km: 41, "Days without use": 12, Alerts: 2 }),
  ]);
  const rows = historySheets(history)[0]!.data.map(values);
  expect(rows[0]).toEqual(["FleetPulse · Transportes Andinos"]);
  expect(rows[1]![0]).toMatch(/^Summary · Dec 21.+27, 2026 · Downloaded Dec 27, 2026, 6:00.PM by Ana$/);
  expect(rows[3]!.filter((value) => value !== undefined)).toEqual([2, 41, 120 / 1440, 2]);
});

it("has the same totals in the Summary and in the other sheets", () => {
  const total = table("Summary").at(-1)!;
  const days = table("Days");
  expect(days).toHaveLength(14);
  expect([add(days, "Trips"), add(days, "km"), add(days, "Alerts")]).toEqual([total.Trips, total.km, total.Alerts]);
  expect(add(days, "Time moving")).toBeCloseTo(total["Hours moving"] as number);
  expect(table("Trips").slice(0, -1)).toHaveLength(total.Trips as number);
  expect(table("Alerts")).toHaveLength(total.Alerts as number);
});

it("groups 30 days by week", () => {
  const month = table("Summary", { ...history, from: "2026-11-28" });
  expect(Object.keys(month[0]!).slice(2, 7).map((title) => title.replace(/\s/g, " "))).toEqual(["Nov 28 – 29", "Nov 30 – Dec 6", "Dec 7 – 13", "Dec 14 – 20", "Dec 21 – 27"]);
  expect(Object.values(month[0]!).slice(2, 8)).toEqual([0, 0, 0, 0, 2, 2]);
});

it("writes real dates with the clock of Ecuador, real numbers and real durations", () => {
  expect(table("Trips")).toEqual([
    { Date: new Date("2026-12-21"), Vehicle: "ABC-1234", Driver: "Carlos", Customer: "Ana Torres", From: "Quito", To: "Guayaquil",
      Left: new Date("2026-12-21T08:10Z"), Arrived: new Date("2026-12-21T08:52Z"), Time: 42 / 1440, Stopped: 11 / 1440, km: 11.4, State: "Arrived" },
    { Date: new Date("2026-12-22"), Vehicle: "ABC-1234", Driver: "Carlos", Customer: "Without customer", From: "Quito", To: "Guayaquil",
      Left: new Date("2026-12-22T23:30Z"), Arrived: "Not available", Time: "Not available", Stopped: "Not available", km: "Not available", State: "On the way" },
    expect.objectContaining({ Date: "Total", Customer: "2 trips", Time: 42 / 1440, km: 11.4 }),
  ]);
  expect(table("Days")[0]).toEqual({
    Vehicle: "ABC-1234", Day: new Date("2026-12-21"), Trips: 1, km: 20.5, "Time moving": 60 / 1440, "Time stopped": 30 / 1440,
    "First start": new Date("2026-12-21T08:00Z"), "Last stop": new Date("2026-12-21T09:30Z"), "Top speed (km/h)": 78, Alerts: 1,
  });
  expect(table("Alerts")).toEqual([
    expect.objectContaining({ Vehicle: "TUL-0456", Driver: "Not available", Detail: "Not available", End: "Not available", Lasted: "Not available" }),
    { Vehicle: "ABC-1234", Driver: "Carlos", Alert: "Speed limit exceeded", Detail: "104 km/h", Street: "Av. Amazonas",
      Start: new Date("2026-12-21T08:20Z"), End: new Date("2026-12-21T08:22Z"), Lasted: 2 / 1440 },
  ]);
});

it("shows kilometers and hours to an account without trips", () => {
  const personal = { ...history, hasTrips: false, vehicles: [{ ...busy, trips: [] }] };
  expect(historySheets(personal).map(({ sheet }) => sheet)).toEqual(["Summary", "Days", "Alerts"]);
  expect(table("Summary", personal)[0]).toEqual({
    Vehicle: "ABC-1234", Driver: "Rosa", "Mon 21": 20.5, "Tue 22": 20.5, "Wed 23": "Not available", "Thu 24": "Not available", "Fri 25": "Not available",
    "Sat 26": "Not available", "Sun 27": "Not available", km: 41, "Hours moving": 120 / 1440, "Days without use": 5, Alerts: 1,
  });
  expect(table("Days", personal)[0]).not.toHaveProperty("Trips");
});

it("writes a name of the user as a text, never as a formula", () => {
  const named = { ...history, vehicles: [{ ...busy, trips: [trip("21", { customerName: "=1+1" })] }] };
  const { data, stickyRowsCount } = historySheets(named)[1]!;
  expect(data[stickyRowsCount]![3]).toMatchObject({ value: "=1+1", type: String });
});

it("makes a file", async () => {
  expect((await historyFile(history)).size).toBeGreaterThan(5000);
});

it("writes the whole file in Spanish", () => {
  const lowBattery = { ...busy, alerts: [{ ...alert, value: "Battery at 12%" }] };
  const spanish = { ...history, language: "es" as const, vehicles: [lowBattery, parked] };
  expect(historySheets(spanish).map(({ sheet }) => sheet)).toEqual(["Resumen", "Viajes", "Días", "Alertas"]);
  expect(historySheets(spanish)[0]!.data.map(values)[1]![0]).toMatch(/^Resumen · 21.+27 de dic de 2026 · Descargado el 27 dic 2026, 6:00.p\.\sm\. por Ana$/);
  expect(table("Resumen", spanish)[1]).toMatchObject({ Conductor: "No disponible", "lun 21": 0, km: "No disponible", "Días sin uso": 7 });
  expect(table("Viajes", spanish)[1]).toMatchObject({ Cliente: "Sin cliente", Llegada: "No disponible", Estado: "En camino" });
  expect(table("Alertas", spanish)[1]).toMatchObject({ Alerta: "Límite de velocidad superado", Detalle: "Batería al 12%", Calle: "Av. Amazonas" });
});
