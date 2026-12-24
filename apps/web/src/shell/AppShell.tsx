import type { ReactNode } from "react";
import { Brand } from "./Brand";
import type { MenuItem, Page } from "./menu";
import { TabBar } from "./TabBar";
import { usePhone } from "./usePhone";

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

// View: side menu of the Figma operator app (FTW-135); on phones it is a bottom bar (FTW-240).
export function AppShell({ menu, page, onNavigate, userName, userDetail, onSignOut, children }: AppShellProps) {
  const initials = (userName ?? "")
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
  const phone = usePhone();
  const account = (
    <>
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
    </>
  );
  if (phone) {
    return (
      <div className="fp-shell">
        <main className="fp-main">{children}</main>
        <TabBar menu={menu} page={page} onNavigate={onNavigate} account={account} />
      </div>
    );
  }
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
                onClick={() => onNavigate(id)}
              >
                {/* The Figma icon is a mask, so it takes the text color of the item. */}
                <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
                {label}
              </button>
            </li>
          ))}
        </ul>
        <div className="fp-sidebar__user">{account}</div>
      </nav>
      <main className="fp-main">{children}</main>
    </div>
  );
}
