import type { ReactNode } from "react";
import { GlassDrop, liquidGlass, useGlassDrag } from "@fleetpulse/ui";
import moreIcon from "../assets/more.svg";
import { useTexts } from "../features/shared/language";
import type { MenuItem, Page } from "./menu";
import { MoreSheet, SHEET_ID } from "./MoreSheet";
import { SHELL_TEXTS } from "./texts";

// The sections used every day stay on the bar; the rest opens from "More".
const DAILY: Page[] = ["map", "trips", "vehicles", "alerts"];

export interface TabBarProps {
  menu: MenuItem[];
  page: Page;
  onNavigate: (page: Page) => void;
  /** Content of the end of the "More" sheet. Without it the bar shows only the menu. */
  account?: ReactNode;
}

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

/** Bottom bar of the phone (FTW-240): tap a section, or drag the glass over the bar and let it go. */
export function TabBar({ menu, page, onNavigate, account }: TabBarProps) {
  const t = useTexts(SHELL_TEXTS);
  const tabs = account ? menu.filter(({ id }) => DAILY.includes(id)) : menu;
  const rest = menu.filter((item) => !tabs.includes(item));
  const count = tabs.length + (account ? 1 : 0);
  const active = tabs.findIndex(({ id }) => id === page);
  const { className, ...track } = useGlassDrag({
    count,
    active: active === -1 ? count - 1 : active,
    onDrop(index) {
      if (index === tabs.length) document.getElementById(SHEET_ID)?.showPopover();
      else if (tabs[index]) onNavigate(tabs[index].id);
    },
  });

  return (
    <>
      <nav className={`fp-tabbar ${className}`} aria-label={t.mainMenu} {...track}>
        {/* The bar is a layer of its own: glass inside glass only bends what is in the outer one. */}
        <span className="fp-tabbar__bar fp-glass" ref={liquidGlass} aria-hidden="true" />
        <GlassDrop />
        <ul>
          {tabs.map(({ id, label, tab = label, icon }) => (
            <li key={label}>
              <button
                type="button"
                className="fp-tab"
                aria-current={page === id ? "page" : undefined}
                onClick={() => onNavigate(id)}
              >
                <Icon src={icon} />
                {tab}
              </button>
            </li>
          ))}
          {account && (
            <li>
              <button type="button" className="fp-tab" aria-current={active === -1 ? "true" : undefined} popoverTarget={SHEET_ID}>
                <Icon src={moreIcon} />
                {t.more}
              </button>
            </li>
          )}
        </ul>
      </nav>
      {account && (
        <MoreSheet items={rest} page={page} onNavigate={onNavigate}>
          {account}
        </MoreSheet>
      )}
    </>
  );
}
