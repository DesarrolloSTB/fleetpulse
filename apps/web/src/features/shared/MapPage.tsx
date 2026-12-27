import type { ReactNode } from "react";
import { MapSheet, usePhone } from "@fleetpulse/ui";

export interface MapPageProps {
  /** Name of the list for screen readers. */
  label: string;
  /** What the list shows: each new content starts in the middle of a phone. */
  view: string;
  map: ReactNode;
  /** The driver app is always a phone, also on a computer. */
  phone?: boolean;
  children: ReactNode;
}

/** A page where the map fills the screen and a list floats over it: at the left on a computer, a card on a phone (FTW-331). */
export function MapPage({ label, view, map, phone = false, children }: MapPageProps) {
  const small = usePhone();
  if (small || phone) {
    return (
      <div className="fp-under-sheet">
        <MapSheet label={label} view={view} map={map}>
          {children}
        </MapSheet>
      </div>
    );
  }
  return (
    <div className="fp-map-page">
      {map}
      <div className="fp-map-page__scroll">
        <section className="fp-map-page__panel" aria-label={label}>
          {children}
        </section>
      </div>
    </div>
  );
}
