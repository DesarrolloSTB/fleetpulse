import { useEffect, useState, type ReactNode } from "react";
import type { Me } from "../model/user";
import logo from "../assets/logo.svg";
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
import radioIcon from "../assets/radio.svg";
import userIcon from "../assets/user.svg";
import sunIcon from "../assets/sun.svg";
import moonIcon from "../assets/moon.svg";

export type Page =
  | "map" | "trips" | "vehicles" | "routes" | "customers" | "users" | "alerts" | "history" | "subscription" | "account";
/** The vehicle is only for the pages that open with one chosen, like the route history. */
export type Navigate = (page: Page, vehicleId?: string) => void;

export interface MenuItem {
  /** Null: the entry is in the Figma menu but its screen comes with a later task, so it does nothing yet. */
  id: Page | null;
  label: string;
  icon: string;
}

const soon = (label: string, icon: string): MenuItem => ({ id: null, label, icon });

// Figma "Menus by plan" (FTW-182). The first item is the home page of the user.
export function menuFor({ role, plan }: Me): [MenuItem & { id: Page }, ...MenuItem[]] {
  const alerts = { id: "alerts", label: "Alerts", icon: bellIcon } as const;
  // The driver sees only the assigned vehicle (FTW-183); the other tabs of the Figma bottom bar come later.
  if (role === "DRIVER") {
    const tabs = [
      soon("Tracking", radioIcon),
      alerts,
      { id: "account", label: "Account", icon: userIcon } as const,
    ];
    return [{ id: "map", label: "My vehicle", icon: carIcon }, ...tabs];
  }
  const map = { id: "map", label: "Live map", icon: mapIcon } as const;
  const history: MenuItem = { id: "history", label: "Route history", icon: historyIcon };
  // The owner sees only their vehicles: the API filters them too.
  if (role === "VEHICLE_OWNER") return [map, { id: "vehicles", label: "My vehicles", icon: truckIcon }, alerts, history];
  const vehicles: MenuItem = { id: "vehicles", label: "Vehicles", icon: truckIcon };
  const tail = [alerts, history, { id: "subscription", label: "Subscription", icon: cardIcon } as const];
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

export interface AppShellProps {
  menu: MenuItem[];
  page: Page;
  onNavigate: (page: Page) => void;
  userName: string | null;
  /** Role and plan under the name, for example "Account admin · Fleet". */
  userDetail: string;
  onSignOut: () => void;
  children: ReactNode;
}

// View: side menu of the Figma operator app (FTW-135); on phones it becomes a bottom bar.
export function AppShell({ menu, page, onNavigate, userName, userDetail, onSignOut, children }: AppShellProps) {
  const initials = (userName ?? "")
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
  return (
    <div className="fp-shell">
      <nav className="fp-sidebar" aria-label="Main">
        <Brand />
        <ul className="fp-sidebar__nav">
          {menu.map(({ id, label, icon }) => (
            <li key={label}>
              <button
                type="button"
                className="fp-nav-item"
                aria-current={page === id ? "page" : undefined}
                disabled={id === null}
                onClick={() => id && onNavigate(id)}
              >
                {/* The Figma icon is a mask, so it takes the text color of the item. */}
                <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
                {label}
              </button>
            </li>
          ))}
        </ul>
        <div className="fp-sidebar__user">
          <ThemeToggle />
          <span className="fp-sidebar__who">
            <span className="fp-avatar" aria-hidden="true">
              {initials}
            </span>
            <span>
              {userName}
              <small className="fp-sidebar__detail">{userDetail}</small>
            </span>
          </span>
          <button type="button" className="fp-nav-item" onClick={onSignOut}>
            Logout
          </button>
        </div>
      </nav>
      <main className="fp-main">{children}</main>
    </div>
  );
}

type Theme = "light" | "dark";
const THEMES: readonly Theme[] = ["light", "dark"];

/** Light or dark theme, kept with the same key as the landing and the Keycloak theme (FTW-136). */
export function useTheme() {
  const [theme, setTheme] = useState<Theme>(() => (localStorage.getItem("fleetpulse-theme") === "dark" ? "dark" : "light"));
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    localStorage.setItem("fleetpulse-theme", theme);
  }, [theme]);
  return [theme, setTheme] as const;
}

// Light / Dark switch of the Figma sidebar.
function ThemeToggle() {
  const [theme, setTheme] = useTheme();
  return (
    <div className="fp-segmented fp-theme" role="group" aria-label="Theme">
      {THEMES.map((value) => (
        <button
          key={value}
          type="button"
          className="fp-segmented__item"
          aria-pressed={theme === value}
          onClick={() => setTheme(value)}
        >
          <span className="fp-icon" style={{ maskImage: `url("${value === "light" ? sunIcon : moonIcon}")` }} aria-hidden="true" />
          {value === "light" ? "Light" : "Dark"}
        </button>
      ))}
    </div>
  );
}

export function Brand() {
  return (
    <span className="fp-brand">
      <img className="fp-brand__logo" src={logo} alt="" width={32} height={32} />
      FleetPulse
    </span>
  );
}

export function TopBar({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <header className="fp-topbar">
      <h1 className="fp-topbar__title">{title}</h1>
      <div className="fp-topbar__meta">{children}</div>
    </header>
  );
}
