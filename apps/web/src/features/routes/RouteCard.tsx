import { useMemo, type ReactNode } from "react";
import type { SavedRoute } from "../../model/trips";
import { lineKm, toLine } from "../map/lines";
import { OpenCard } from "../shared/OpenCard";
import { PATH_LABELS } from "./pathType";
import { pathLabel } from "./routeDraft";

export interface RouteCardProps {
  route: SavedRoute;
  open: boolean;
  onToggle: () => void;
  /** Its buttons, only in the open card. */
  children: ReactNode;
}

// View: one saved route in the list. A click shows it on the map (FTW-331).
export function RouteCard({ route, open, onToggle, children }: RouteCardProps) {
  const km = useMemo(() => lineKm(toLine(route.geometry)), [route.geometry]);
  const path = pathLabel(route);
  return (
    <OpenCard
      open={open}
      onToggle={onToggle}
      title={path}
      summary={
        <>
          {route.name !== path && <span>{route.name}</span>}
          <small>
            {km.toFixed(0)} km · {PATH_LABELS[route.calculationType]}
          </small>
        </>
      }
    >
      <div className="fp-actions">{children}</div>
    </OpenCard>
  );
}
