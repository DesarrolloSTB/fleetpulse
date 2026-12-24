import type { ReactNode } from "react";
import { ThemeButton } from "./ThemeButton";

export function TopBar({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <header className="fp-topbar">
      <h1 className="fp-topbar__title">{title}</h1>
      <div className="fp-topbar__meta">{children}</div>
      <ThemeButton className="fp-topbar__theme" />
    </header>
  );
}
