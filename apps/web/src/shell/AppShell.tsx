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
import sunIcon from "../assets/sun.svg";
import moonIcon from "../assets/moon.svg";

export type Page = "map" | "vehicles" | "users";

export interface MenuItem {
  /** Null: the entry is in the Figma menu but its screen comes with a later task, so it does nothing yet. */
  id: Page | null;
  label: string;
  icon: string;
}

const soon = (label: string, icon: string): MenuItem => ({ id: null, label, icon });

// Figma "Menus by plan" (FTW-182). The first item is the home page of the user.
export function menuFor({ role, plan }: Me): [MenuItem & { id: Page }, ...MenuItem[]] {
  // The driver sees only the assigned vehicle: the API already filters the list (FTW-183 gives it its own screen).
  if (role === "DRIVER") return [{ id: "map", label: "My vehicle", icon: truckIcon }];
  const map = { id: "map", label: "Live map", icon: mapIcon } as const;
  // The owner sees only their vehicles: the API filters them too.
  if (role === "VEHICLE_OWNER") return [map, { id: "vehicles", label: "My vehicles", icon: truckIcon }];
  const vehicles: MenuItem = { id: "vehicles", label: "Vehicles", icon: truckIcon };
  const tail = [soon("Alerts", bellIcon), soon("Route history", historyIcon), soon("Subscription", cardIcon)];
  if (plan === "PERSONAL") return [map, vehicles, ...tail];
  return [
    map,
    soon("Trips", routeIcon),
    vehicles,
    soon("Saved routes", bookmarkIcon),
    soon("Customers", buildingIcon),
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

// Light / Dark switch of the Figma sidebar. Same key as the landing and the Keycloak theme (FTW-136).
function ThemeToggle() {
  const [theme, setTheme] = useState<Theme>(() => (localStorage.getItem("fleetpulse-theme") === "dark" ? "dark" : "light"));
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    localStorage.setItem("fleetpulse-theme", theme);
  }, [theme]);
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
