import { useState } from "react";

type Theme = "light" | "dark";

/**
 * Light or dark theme. index.html starts with the one of the device; a choice made here is kept with
 * the same key as the landing and the Keycloak theme (FTW-136, FTW-301).
 */
export function useTheme() {
  const [theme, setTheme] = useState<Theme>(() => (document.documentElement.dataset.theme === "dark" ? "dark" : "light"));
  const choose = (next: Theme) => {
    document.documentElement.dataset.theme = next;
    localStorage.setItem("fleetpulse-theme", next);
    setTheme(next);
  };
  return [theme, choose] as const;
}
