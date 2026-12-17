import type { ReactNode } from "react";
import logo from "../assets/logo.svg";
import mapIcon from "../assets/map.svg";
import truckIcon from "../assets/truck.svg";
import usersIcon from "../assets/users.svg";

export type Page = "map" | "vehicles" | "users";

// Only the sections that already exist; the others of the Figma menu come with their tasks.
const PAGES = [
  { id: "map", label: "Live map", icon: mapIcon },
  { id: "vehicles", label: "Vehicles", icon: truckIcon },
  { id: "users", label: "Users", icon: usersIcon },
] as const;

export interface AppShellProps {
  page: Page;
  onNavigate: (page: Page) => void;
  userName: string | null;
  /** Users is only for the account admin (FTW-177); the API checks it again. */
  isAdmin: boolean;
  onSignOut: () => void;
  children: ReactNode;
}

// View: side menu of the Figma operator app (FTW-135); on phones it becomes a bottom bar.
export function AppShell({ page, onNavigate, userName, isAdmin, onSignOut, children }: AppShellProps) {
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
          {PAGES.filter(({ id }) => isAdmin || id !== "users").map(({ id, label, icon }) => (
            <li key={id}>
              <button
                type="button"
                className="fp-nav-item"
                aria-current={page === id ? "page" : undefined}
                onClick={() => onNavigate(id)}
              >
                {/* The Figma icon is a mask, so it takes the text color of the item. */}
                <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
                {label}
              </button>
            </li>
          ))}
        </ul>
        <div className="fp-sidebar__user">
          <span className="fp-sidebar__who">
            <span className="fp-avatar" aria-hidden="true">
              {initials}
            </span>
            {userName}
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
