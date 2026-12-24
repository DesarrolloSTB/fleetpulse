import type { ReactNode } from "react";
import { liquidGlass, Wordmark } from "@fleetpulse/ui";
import type { MenuItem, Page } from "./menu";
import { Logo } from "./Logo";
import { TabBar } from "./TabBar";
import { ThemeButton } from "./ThemeButton";

export interface PhoneShellProps {
  title: string;
  menu: MenuItem[];
  page: Page;
  onNavigate: (page: Page) => void;
  children: ReactNode;
}

// Figma owner-driver "Web · My vehicle": the app keeps the phone width, centered on a lavender page, with tabs at the bottom.
export function PhoneShell({ title, menu, page, onNavigate, children }: PhoneShellProps) {
  return (
    <div className="fp-phone-page">
      <div className="fp-phone">
        <main className="fp-phone__main">
          <header className="fp-phone__bar">
            {page === "map" ? <Wordmark /> : <Logo />}
            <h1 className={page === "map" ? "fp-sr-only" : undefined}>{title}</h1>
            <ThemeButton className="fp-glass" ref={liquidGlass} />
          </header>
          {children}
        </main>
        <TabBar menu={menu} page={page} onNavigate={onNavigate} />
      </div>
    </div>
  );
}
