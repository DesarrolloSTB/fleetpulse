import type { ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";
import { usePhone } from "../../shell/usePhone";
import { MapSheet } from "./MapSheet";

export interface MapWindowProps {
  title: string;
  /** On a phone, each new view puts the fields back in the middle. */
  view: string;
  map: ReactNode;
  children: ReactNode;
}

/** A window that is a big map: its fields float over it on a computer, and slide over it on a phone (FTW-342). */
export function MapWindow({ title, view, map, children }: MapWindowProps) {
  if (usePhone()) {
    return (
      <div className="fp-under-sheet">
        <MapSheet label={title} view={view} map={map}>
          <div className="fp-panel">{children}</div>
        </MapSheet>
      </div>
    );
  }
  return (
    <div className="fp-map-page">
      {map}
      <div className="fp-panel fp-glass" ref={liquidGlass}>
        {children}
      </div>
    </div>
  );
}
