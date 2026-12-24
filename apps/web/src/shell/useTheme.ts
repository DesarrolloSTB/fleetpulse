import { useEffect, useState } from "react";

type Theme = "light" | "dark";

/** Light or dark theme, kept with the same key as the landing and the Keycloak theme (FTW-136). */
export function useTheme() {
  const [theme, setTheme] = useState<Theme>(() => (localStorage.getItem("fleetpulse-theme") === "dark" ? "dark" : "light"));
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
    localStorage.setItem("fleetpulse-theme", theme);
  }, [theme]);
  return [theme, setTheme] as const;
}
