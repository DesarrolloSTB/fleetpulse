import { useEffect, useMemo, useState } from "react";
import type { Role } from "../../model/user";
import { VehicleListView } from "../vehicles/VehicleListView";
import type { VehicleListState } from "../vehicles/useVehicleList";
import type { VehicleRow } from "../vehicles/vehicleRow";
import type { Navigate } from "../../shell/menu";
import { usePhone } from "../../shell/usePhone";
import { LiveMapView } from "./LiveMapView";
import { VehicleDetailPanel } from "./VehicleDetailPanel";

export type SignalFilter = "all" | "online" | "parked" | "stopped" | "no-signal";

const FILTERS: readonly { id: SignalFilter; label: string }[] = [
  { id: "all", label: "All statuses" },
  { id: "online", label: "Online" },
  { id: "parked", label: "Parked" },
  { id: "stopped", label: "Tracking stopped" },
  { id: "no-signal", label: "No signal" },
];

/** Vehicle panel and its margin, in pixels. On a phone it is under the map. */
const PANEL_WIDTH = 332;

/** "No signal" includes the vehicles that never reported. */
function matchesSignal(row: VehicleRow, filter: SignalFilter): boolean {
  if (filter === "all") return true;
  if (filter === "no-signal") return row.status === "offline" || row.status === "no-data";
  return row.status === filter;
}

export interface LiveMapPageProps {
  state: VehicleListState;
  rows: VehicleRow[];
  connected: boolean;
  role: Role | null;
  /** From GET /v1/me (FTW-180): gates the Share button of the detail panel (FTW-181). */
  canShareLinks: boolean;
  canUsePhoneGps: boolean;
  accessToken: string;
  onNavigate: Navigate;
  /** Plate search of the top bar (Figma screen 4). */
  query: string;
  onRetry: () => void;
  onSignIn: () => void;
}

// View model of the live map screen: the selected vehicle, and what the list shows (FTW-178).
export function LiveMapPage({ state, rows, connected, role, canShareLinks, canUsePhoneGps, accessToken, query, onNavigate, onRetry, onSignIn }: LiveMapPageProps) {
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [filter, setFilter] = useState<SignalFilter>("all");
  const phone = usePhone();

  // Escape closes the panel wherever the focus is.
  useEffect(() => {
    if (selectedId === null) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setSelectedId(null);
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [selectedId]);

  const visible = useMemo(() => {
    const text = query.trim().toLowerCase();
    return rows.filter(
      (row) => (text === "" || row.plate.toLowerCase().includes(text)) && matchesSignal(row, filter),
    );
  }, [rows, query, filter]);

  // From rows and not from visible: the panel stays open when a filter hides its vehicle.
  const selected = rows.find((row) => row.id === selectedId) ?? null;

  return (
    <div className="fp-livemap">
      <aside className="fp-livemap__list" aria-label="Vehicle list">
        <div className="fp-livemap__heading">
          <h2>Vehicles</h2>
          <select
            className="fp-livemap__filter"
            aria-label="Signal filter"
            value={filter}
            onChange={(event) => setFilter(event.target.value as SignalFilter)}
          >
            {FILTERS.map(({ id, label }) => (
              <option key={id} value={id}>
                {label}
              </option>
            ))}
          </select>
        </div>
        <VehicleListView
          variant="cards"
          state={state}
          rows={visible}
          onRetry={onRetry}
          onSignIn={onSignIn}
          selectedId={selectedId}
          onSelect={setSelectedId}
        />
      </aside>
      <LiveMapView rows={visible} connected={connected} selectedId={selectedId} onSelect={setSelectedId} covered={phone ? 0 : PANEL_WIDTH} />
      {selected !== null && (
        <VehicleDetailPanel
          row={selected}
          role={role}
          canShareLinks={canShareLinks}
          canUsePhoneGps={canUsePhoneGps}
          floating={!phone}
          accessToken={accessToken}
          onNavigate={onNavigate}
          onClose={() => setSelectedId(null)}
        />
      )}
    </div>
  );
}
