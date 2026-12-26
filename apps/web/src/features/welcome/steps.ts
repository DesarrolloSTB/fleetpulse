import type { Me } from "../../model/user";
import type { Scene, Vehicle } from "./camera";
import type { CardId } from "./StepCard";
import type { PhoneStep } from "./phoneSteps";
import type { TextId } from "./texts";

export interface Step {
  id: TextId;
  scene: Scene;
  card?: CardId;
  /** The button asks the phone for this permission. */
  ask?: PhoneStep;
}

const truck = (at: number, more: Partial<Vehicle> = {}): Vehicle => ({ route: "trip", at, ...more });
const TRIP = ["trip"] as const;
const drive = (at: number, stops: number, zoom: number, more: Partial<Scene> = {}): Scene =>
  ({ drive: true, zoom, stops, lines: TRIP, vehicles: [truck(at)], ...more });
const detour: Scene = { center: [850, 1160], zoom: 1.2, lines: ["plan", "detour"], vehicles: [{ route: "detour", at: 0.12, to: 0.6, color: "alert" }] };

/** Before the sign-in, for everybody. */
export const INTRO: readonly Step[] = [
  {
    id: "live",
    card: "live",
    scene: { center: [640, 1040], zoom: 0.82, lines: TRIP, vehicles: [truck(0.24, { to: 0.5 }), { route: "plan", at: 0.3, to: 0.55, color: "calm" }] },
  },
  { id: "alerts", card: "offRoute", scene: detour },
  { id: "link", card: "link", scene: { center: [1000, 600], zoom: 1.02, lines: TRIP, vehicles: [truck(0.78, { to: 0.95 })] } },
];

const DRIVER: readonly Step[] = [
  { id: "driver", scene: drive(0.08, 0, 1.1) },
  { id: "location", card: "idle", ask: "location", scene: drive(0.19, 1, 1.3) },
  { id: "notifications", card: "notification", ask: "notifications", scene: drive(0.31, 2, 1.15) },
  { id: "battery", card: "clock", ask: "battery", scene: drive(0.43, 3, 1.15, { night: true }) },
  { id: "maker", card: "maker", ask: "maker", scene: drive(0.56, 4, 1.15) },
  { id: "driverReady", card: "idle", scene: { center: [695, 850], zoom: 0.5, lines: TRIP, stops: 9, vehicles: [truck(1)] } },
];

const ADMIN: readonly Step[] = [
  { id: "admin", scene: { center: [650, 900], zoom: 0.56 } },
  { id: "fleet", card: "speed", scene: { zoom: 1.2, lines: TRIP, vehicles: [truck(0.3, { label: "Truck 01" })] } },
  {
    id: "team",
    scene: {
      center: [690, 1040],
      zoom: 0.68,
      vehicles: [truck(0.5, { label: "driver" }), { route: "avenue", at: 0.4, color: "calm", label: "owner" }, { route: "plan", at: 0.3, color: "calm", label: "driver" }],
    },
  },
  { id: "adminAlerts", card: "offRoute", scene: detour },
  {
    id: "adminReady",
    scene: {
      center: [740, 960],
      zoom: 0.6,
      lines: TRIP,
      vehicles: [truck(0.6, { label: "Truck 01" }), { route: "avenue", at: 0.62, color: "calm", label: "Truck 02" }, { route: "plan", at: 0.5, color: "calm", label: "Truck 03" }],
    },
  },
];

const OWNER: readonly Step[] = [
  { id: "owner", scene: { center: [690, 960], zoom: 0.85, vehicles: [truck(0.48), { route: "avenue", at: 0.45 }] } },
  { id: "stats", card: "stats", scene: { zoom: 1.05, lines: TRIP, vehicles: [truck(0.6)] } },
  { id: "adminAlerts", card: "offRoute", scene: detour },
  { id: "ownerReady", scene: { center: [790, 820], zoom: 0.62, lines: TRIP, vehicles: [truck(0.8), { route: "avenue", at: 0.8 }] } },
];

const PERSONAL: readonly Step[] = [
  { id: "personal", scene: { center: [700, 850], zoom: 0.6 } },
  { id: "source", card: "source", scene: { zoom: 1.15, vehicles: [truck(0.5, { car: true })] } },
  // This plan has no routes, so its vehicle cannot leave one.
  { id: "personalAlerts", card: "tooFast", scene: { zoom: 1.15, vehicles: [truck(0.5, { to: 0.64, car: true, color: "alert" })] } },
  { id: "personalReady", scene: { center: [770, 820], zoom: 0.58, lines: TRIP, vehicles: [truck(0.8, { car: true })] } },
];

/** The first windows of each kind of user. "missing" are the permissions that this phone still needs. */
export function stepsFor({ role, plan }: Pick<Me, "role" | "plan">, missing: readonly PhoneStep[]): readonly Step[] {
  if (role === "DRIVER") return DRIVER.filter(({ ask }) => !ask || missing.includes(ask));
  if (role === "VEHICLE_OWNER") return OWNER;
  return plan === "PERSONAL" ? PERSONAL : ADMIN;
}
