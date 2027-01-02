import type { Language } from "../features/shared/language";
import type { Me } from "../model/user";
import mapIcon from "../assets/map.svg";
import truckIcon from "../assets/truck.svg";
import usersIcon from "../assets/users.svg";
import routeIcon from "../assets/route.svg";
import bookmarkIcon from "../assets/bookmark.svg";
import buildingIcon from "../assets/building.svg";
import bellIcon from "../assets/bell.svg";
import historyIcon from "../assets/history.svg";
import sparklesIcon from "../assets/sparkles.svg";
import cardIcon from "../assets/card.svg";
import carIcon from "../assets/car.svg";
import userIcon from "../assets/user.svg";
import { SHELL_TEXTS } from "./texts";

export type Page =
  | "map" | "trips" | "vehicles" | "routes" | "customers" | "users" | "alerts" | "history" | "assistant" | "subscription" | "account";
/** The vehicle and the day (year-month-day) are only for the pages that open with them chosen, like the route history. */
export type Navigate = (page: Page, vehicleId?: string, day?: string) => void;

export interface MenuItem {
  id: Page;
  label: string;
  /** A shorter name for the bar of a phone. */
  tab?: string;
  icon: string;
}

// Figma "Menus by plan" (FTW-182). The first item is the home page of the user.
export function menuFor({ role, plan, canAddTrips }: Me, language: Language = "en"): [MenuItem, ...MenuItem[]] {
  const t = SHELL_TEXTS[language];
  const account = { id: "account", label: t.account, icon: userIcon } as const;
  const alerts = { id: "alerts", label: t.alerts, icon: bellIcon } as const;
  const trips: MenuItem = { id: "trips", label: t.trips, icon: routeIcon };
  // The driver sees only the assigned vehicle (FTW-183). The phone as GPS is in "My vehicle" (FTW-194).
  // The trip of now is there too: Trips is only for a driver who can change the list (FTW-343).
  if (role === "DRIVER") {
    return [
      { id: "map", label: t.myVehicle, icon: carIcon },
      ...(canAddTrips ? [trips] : []),
      alerts,
      account,
    ];
  }
  const map = { id: "map", label: t.map, tab: t.mapTab, icon: mapIcon } as const;
  const history: MenuItem = { id: "history", label: t.history, icon: historyIcon };
  // The owner sees only their vehicles: the API filters them too.
  if (role === "VEHICLE_OWNER") return [map, trips, { id: "vehicles", label: t.myVehicles, tab: t.vehicles, icon: truckIcon }, alerts, history, account];
  const vehicles: MenuItem = { id: "vehicles", label: t.vehicles, icon: truckIcon };
  const subscription: MenuItem = { id: "subscription", label: t.subscription, icon: cardIcon };
  if (plan === "PERSONAL") return [map, vehicles, alerts, history, subscription, account];
  return [
    map,
    trips,
    vehicles,
    { id: "routes", label: t.routes, icon: bookmarkIcon },
    { id: "customers", label: t.customers, icon: buildingIcon },
    { id: "users", label: t.users, icon: usersIcon },
    alerts,
    history,
    // The API refuses the other plans (FTW-235).
    ...(plan === "BUSINESS" ? [{ id: "assistant", label: t.assistant, icon: sparklesIcon } as const] : []),
    subscription,
    account,
  ];
}
