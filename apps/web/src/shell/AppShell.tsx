import type { ReactNode } from "react";
import { usePhone } from "@fleetpulse/ui";
import chevronIcon from "../assets/chevron.svg";
import logoutIcon from "../assets/logout.svg";
import { useTexts } from "../features/shared/language";
import { Brand } from "./Brand";
import { Logo } from "./Logo";
import type { MenuItem, Page } from "./menu";
import { SideMenu } from "./SideMenu";
import { TabBar } from "./TabBar";
import { SHELL_TEXTS } from "./texts";
import { useCollapsed } from "./useCollapsed";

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
  const t = useTexts(SHELL_TEXTS);
  const initials = (userName ?? "")
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
  const phone = usePhone();
  const [collapsed, toggle] = useCollapsed("menu");
  const narrow = collapsed && !phone;
  const nameClass = narrow ? "fp-sr-only" : undefined;
  const account = (
    <>
      <span className="fp-sidebar__who">
        <span className="fp-avatar" aria-hidden="true">
          {initials}
        </span>
        <span className={nameClass}>
          {userName}
          <small className="fp-sidebar__detail">{userDetail}</small>
        </span>
      </span>
      <button type="button" className="fp-nav-item" title={narrow ? t.logOut : undefined} onClick={onSignOut}>
        <span className="fp-icon" style={{ maskImage: `url("${logoutIcon}")` }} aria-hidden="true" />
        <span className={nameClass}>{t.logOut}</span>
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
      <nav className={`fp-sidebar fp-wordmark--inverse${narrow ? " fp-sidebar--narrow" : ""}`} aria-label={t.mainMenu}>
        {narrow ? <Logo /> : <Brand />}
        <SideMenu menu={menu} page={page} narrow={narrow} onNavigate={onNavigate} />
        <button
          type="button"
          className="fp-nav-item fp-sidebar__toggle"
          aria-label={t.menuNames}
          aria-expanded={!narrow}
          title={narrow ? t.showNames : undefined}
          onClick={toggle}
        >
          <span className="fp-icon fp-icon--chevron" style={{ maskImage: `url("${chevronIcon}")` }} aria-hidden="true" />
          {!narrow && t.collapse}
        </button>
        <div className="fp-sidebar__user">{account}</div>
      </nav>
      <main className="fp-main">{children}</main>
    </div>
  );
}
