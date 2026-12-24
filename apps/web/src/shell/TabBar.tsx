import { useState, type CSSProperties, type PointerEvent, type ReactNode } from "react";
import moreIcon from "../assets/more.svg";
import { liquidGlass } from "../glass/liquidGlass";
import type { MenuItem, Page } from "./menu";
import { MoreSheet, SHEET_ID } from "./MoreSheet";

// The sections used every day stay on the bar; the rest opens from "More".
const DAILY: Page[] = ["map", "trips", "vehicles", "alerts"];
const DRAG_PIXELS = 6;

/** The finger on the bar: where it started, the tab or point under it, and how much the drop stretches. */
interface Press {
  from: number;
  at: number;
  moved: boolean;
  stretch: number;
}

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
  const [drag, setDrag] = useState<Press | null>(null);
  const tabs = account ? menu.filter(({ id }) => DAILY.includes(id)) : menu;
  const rest = menu.filter((item) => !tabs.includes(item));
  const count = tabs.length + (account ? 1 : 0);
  const active = tabs.findIndex(({ id }) => id === page);
  const at = drag?.at ?? (active === -1 ? count - 1 : active);

  /** Place of the finger in tabs: 0 is the center of the first one. */
  function place({ currentTarget, clientX }: PointerEvent<HTMLElement>) {
    const { left, width } = currentTarget.getBoundingClientRect();
    return Math.min(Math.max(((clientX - left) / width) * count - 0.5, 0), count - 1);
  }

  function move(event: PointerEvent<HTMLElement>) {
    if (!drag || (!drag.moved && Math.abs(event.clientX - drag.from) < DRAG_PIXELS)) return;
    // From here the taps of the buttons do not count: the drop follows the finger.
    event.currentTarget.setPointerCapture(event.pointerId);
    setDrag({ ...drag, at: place(event), moved: true, stretch: Math.min(Math.abs(event.movementX) / 40, 0.3) });
  }

  function drop() {
    setDrag(null);
    if (!drag?.moved) return;
    const index = Math.round(drag.at);
    if (index === tabs.length) document.getElementById(SHEET_ID)?.showPopover();
    else if (tabs[index]?.id) onNavigate(tabs[index].id);
  }

  return (
    <>
      <nav
        className={`fp-tabbar${drag ? " fp-tabbar--press" : ""}${drag?.moved ? " fp-tabbar--drag" : ""}`}
        aria-label="Main"
        style={{ "--count": count, "--at": at, "--stretch": drag?.stretch ?? 0 } as CSSProperties}
        onPointerDown={(event) => setDrag({ from: event.clientX, at: Math.round(place(event)), moved: false, stretch: 0 })}
        onPointerMove={move}
        onPointerUp={drop}
        onPointerCancel={() => setDrag(null)}
      >
        {/* The bar is a layer of its own: glass inside glass only bends what is in the outer one. */}
        <span className="fp-tabbar__bar fp-glass" ref={liquidGlass} aria-hidden="true" />
        <span className="fp-tabbar__pill" aria-hidden="true" />
        <span className="fp-tabbar__drop fp-glass" ref={liquidGlass} aria-hidden="true" />
        <ul>
          {tabs.map(({ id, label, icon }) => (
            <li key={label}>
              <button
                type="button"
                className="fp-tab"
                aria-current={page === id ? "page" : undefined}
                onClick={() => onNavigate(id)}
              >
                <Icon src={icon} />
                {label}
              </button>
            </li>
          ))}
          {account && (
            <li>
              <button type="button" className="fp-tab" aria-current={active === -1 ? "true" : undefined} popoverTarget={SHEET_ID}>
                <Icon src={moreIcon} />
                More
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
