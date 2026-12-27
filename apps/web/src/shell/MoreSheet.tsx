import type { ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";
import { useTexts } from "../features/shared/language";
import type { MenuItem, Page } from "./menu";
import { SHELL_TEXTS } from "./texts";

export const SHEET_ID = "more-sections";

export interface MoreSheetProps {
  items: MenuItem[];
  page: Page;
  onNavigate: (page: Page) => void;
  children: ReactNode;
}

/** Sections that do not fit in the bottom bar. The browser closes it with Escape or a tap outside. */
export function MoreSheet({ items, page, onNavigate, children }: MoreSheetProps) {
  const t = useTexts(SHELL_TEXTS);
  return (
    <div id={SHEET_ID} popover="auto" className="fp-more fp-glass" ref={liquidGlass} role="group" aria-label={t.moreSections}>
      {items.length > 0 && (
        <ul>
          {items.map(({ id, label, icon }) => (
            <li key={label}>
              <button
                type="button"
                className="fp-more__item"
                aria-current={page === id ? "page" : undefined}
                popoverTarget={SHEET_ID}
                popoverTargetAction="hide"
                onClick={() => onNavigate(id)}
              >
                <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
                {label}
              </button>
            </li>
          ))}
        </ul>
      )}
      <div className="fp-more__account">{children}</div>
    </div>
  );
}
