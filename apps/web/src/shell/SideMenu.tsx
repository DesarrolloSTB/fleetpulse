import { GlassDrop, useGlassDrag } from "@fleetpulse/ui";
import type { MenuItem, Page } from "./menu";

export interface SideMenuProps {
  menu: MenuItem[];
  page: Page;
  /** Only the icons: the name is a tip of the mouse. */
  narrow?: boolean;
  onNavigate: (page: Page) => void;
}

/** Sections of the side menu: click one, or drag the glass over the list and let it go (FTW-243). */
export function SideMenu({ menu, page, narrow = false, onNavigate }: SideMenuProps) {
  const { className, ...track } = useGlassDrag({
    count: menu.length,
    active: menu.findIndex(({ id }) => id === page),
    vertical: true,
    onDrop: (index) => menu[index] && onNavigate(menu[index].id),
  });
  return (
    <div className={`fp-sidebar__nav ${className}`} {...track}>
      <GlassDrop />
      <ul>
        {menu.map(({ id, label, icon }) => (
          <li key={label}>
            <button
              type="button"
              className="fp-nav-item"
              aria-current={page === id ? "page" : undefined}
              title={narrow ? label : undefined}
              onClick={() => onNavigate(id)}
            >
              {/* The Figma icon is a mask, so it takes the text color of the item. */}
              <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
              <span className={narrow ? "fp-sr-only" : undefined}>{label}</span>
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}
