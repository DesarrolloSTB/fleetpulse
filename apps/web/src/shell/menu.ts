import type { Me } from "../model/user";
import mapIcon from "../assets/map.svg";
import truckIcon from "../assets/truck.svg";
import usersIcon from "../assets/users.svg";
import routeIcon from "../assets/route.svg";
import bookmarkIcon from "../assets/bookmark.svg";
import buildingIcon from "../assets/building.svg";
import bellIcon from "../assets/bell.svg";
import historyIcon from "../assets/history.svg";
import cardIcon from "../assets/card.svg";
import carIcon from "../assets/car.svg";
import userIcon from "../assets/user.svg";

export type Page =
  | "map" | "trips" | "vehicles" | "routes" | "customers" | "users" | "alerts" | "history" | "subscription" | "account";
/** The vehicle and the day (year-month-day) are only for the pages that open with them chosen, like the route history. */
export type Navigate = (page: Page, vehicleId?: string, day?: string) => void;

export interface MenuItem {
  id: Page;
  label: string;
  icon: string;
}

// Figma "Menus by plan" (FTW-182). The first item is the home page of the user.
export function menuFor({ role, plan }: Me): [MenuItem, ...MenuItem[]] {
  const account = { id: "account", label: "Account", icon: userIcon } as const;
  const alerts = { id: "alerts", label: "Alerts", icon: bellIcon } as const;
  // The driver sees only the assigned vehicle (FTW-183). The phone as GPS is in "My vehicle" (FTW-194).
  if (role === "DRIVER") {
    return [
      { id: "map", label: "My vehicle", icon: carIcon },
      alerts,
      account,
    ];
  }
  const map = { id: "map", label: "Live map", icon: mapIcon } as const;
  const history: MenuItem = { id: "history", label: "Route history", icon: historyIcon };
  // The owner sees only their vehicles: the API filters them too.
  if (role === "VEHICLE_OWNER") return [map, { id: "vehicles", label: "My vehicles", icon: truckIcon }, alerts, history, account];
  const vehicles: MenuItem = { id: "vehicles", label: "Vehicles", icon: truckIcon };
  const tail = [alerts, history, { id: "subscription", label: "Subscription", icon: cardIcon } as const, account];
  if (plan === "PERSONAL") return [map, vehicles, ...tail];
  return [
    map,
    { id: "trips", label: "Trips", icon: routeIcon },
    vehicles,
    { id: "routes", label: "Saved routes", icon: bookmarkIcon },
    { id: "customers", label: "Customers", icon: buildingIcon },
    { id: "users", label: "Users", icon: usersIcon },
    ...tail,
  ];
}
