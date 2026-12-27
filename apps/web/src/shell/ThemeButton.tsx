import type { Ref } from "react";
import moonIcon from "../assets/moon.svg";
import sunIcon from "../assets/sun.svg";
import { useTexts } from "../features/shared/language";
import { SHELL_TEXTS } from "./texts";
import { useTheme } from "./useTheme";

/** One small button for light and dark mode: it shows the mode that a click gives. */
export function ThemeButton({ className = "", ref }: { className?: string; ref?: Ref<HTMLButtonElement> }) {
  const t = useTexts(SHELL_TEXTS);
  const [theme, setTheme] = useTheme();
  const next = theme === "light" ? "dark" : "light";
  return (
    <button type="button" ref={ref} className={`fp-round ${className}`} aria-label={next === "dark" ? t.darkTheme : t.lightTheme} onClick={() => setTheme(next)}>
      <span className="fp-icon" style={{ maskImage: `url("${next === "dark" ? moonIcon : sunIcon}")` }} aria-hidden="true" />
    </button>
  );
}
