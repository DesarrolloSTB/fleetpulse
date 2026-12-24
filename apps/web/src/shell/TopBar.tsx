import type { ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";
import { Logo } from "./Logo";
import { ThemeButton } from "./ThemeButton";

/** Glass that also tells the page where the bar ends, as --bar: the live map goes under it (FTW-243). */
function glassBar(bar: HTMLElement | null) {
  if (!bar) return;
  const measure = () => {
    const bottom = Number.parseFloat(getComputedStyle(bar).top) + bar.offsetHeight;
    bar.parentElement?.style.setProperty("--bar", `${bottom}px`);
  };
  measure();
  const clean = liquidGlass(bar);
  const observer = new ResizeObserver(measure);
  observer.observe(bar);
  return () => {
    observer.disconnect();
    clean?.();
  };
}

export function TopBar({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <header className="fp-topbar fp-glass" ref={glassBar}>
      <Logo />
      <h1 className="fp-topbar__title">{title}</h1>
      <div className="fp-topbar__meta">{children}</div>
      <ThemeButton className="fp-topbar__theme" />
    </header>
  );
}
