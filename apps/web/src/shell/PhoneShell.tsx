import type { ReactNode } from "react";
import moonIcon from "../assets/moon.svg";
import sunIcon from "../assets/sun.svg";
import { useTheme, type MenuItem, type Page } from "./AppShell";

export interface PhoneShellProps {
  title: string;
  menu: MenuItem[];
  page: Page;
  onNavigate: (page: Page) => void;
  children: ReactNode;
}

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

// Figma owner-driver "Web · My vehicle": the app keeps the phone width, centered on a lavender page, with tabs at the bottom.
export function PhoneShell({ title, menu, page, onNavigate, children }: PhoneShellProps) {
  const [theme, setTheme] = useTheme();
  const next = theme === "light" ? "dark" : "light";
  return (
    <div className="fp-phone-page">
      <div className="fp-phone">
        {/* Theme toggle of the Figma phone screens: top right, inside the app. */}
        <button type="button" className="fp-round fp-phone__theme" aria-label={`${next} theme`} onClick={() => setTheme(next)}>
          <Icon src={theme === "light" ? moonIcon : sunIcon} />
        </button>
        <main className="fp-phone__main">
          <h1 className="fp-sr-only">{title}</h1>
          {children}
        </main>
        <nav className="fp-tabs" aria-label="Main">
          <ul>
            {menu.map(({ id, label, icon }) => (
              <li key={label}>
                <button
                  type="button"
                  className="fp-tab"
                  aria-current={page === id ? "page" : undefined}
                  disabled={id === null}
                  onClick={() => id && onNavigate(id)}
                >
                  <span className="fp-tab__icon">
                    <Icon src={icon} />
                  </span>
                  {label}
                </button>
              </li>
            ))}
          </ul>
        </nav>
      </div>
    </div>
  );
}
