import type { ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";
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
        <Logo />
        {/* Theme toggle of the Figma phone screens: top right, inside the app. */}
        <ThemeButton className="fp-phone__theme fp-glass" ref={liquidGlass} />
        <main className="fp-phone__main">
          <h1 className="fp-sr-only">{title}</h1>
          {children}
        </main>
        <TabBar menu={menu} page={page} onNavigate={onNavigate} />
      </div>
    </div>
  );
}
