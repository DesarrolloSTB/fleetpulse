import { useEffect, useMemo, useState } from "react";
import { liquidGlass } from "@fleetpulse/ui";
import chevronIcon from "../../assets/chevron.svg";
import type { Role } from "../../model/user";
import { useOpenSos } from "../sos/useOpenSos";
import { VehicleListView } from "../vehicles/VehicleListView";
import type { VehicleListState } from "../vehicles/useVehicleList";
import type { VehicleRow } from "../vehicles/vehicleRow";
import type { Navigate } from "../../shell/menu";
import { useCollapsed } from "../../shell/useCollapsed";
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
  /** The Personal plan has no trips. */
  hasTrips: boolean;
  /** The user travels in the vehicle: the panel has the SOS button and the phone GPS. */
  aboard: boolean;
  accessToken: string;
  onNavigate: Navigate;
  /** Plate search of the top bar (Figma screen 4). */
  query: string;
  onRetry: () => void;
  onSignIn: () => void;
}

// View model of the live map screen: the selected vehicle, and what the list shows (FTW-178).
export function LiveMapPage({ state, rows, connected, role, canShareLinks, hasTrips, aboard, accessToken, query, onNavigate, onRetry, onSignIn }: LiveMapPageProps) {
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [filter, setFilter] = useState<SignalFilter>("all");
  const phone = usePhone();
  const [collapsed, toggle] = useCollapsed("vehicles");
  const showList = phone || !collapsed;

  // Escape closes the panel wherever the focus is, but first the window that is over it.
  useEffect(() => {
    if (selectedId === null) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape" && !document.querySelector("dialog[open]")) setSelectedId(null);
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [selectedId]);

  const sos = useOpenSos(accessToken);
  const visible = useMemo(() => {
    const text = query.trim().toLowerCase();
    // A vehicle with an SOS is first, and no filter hides it.
    const inDanger = new Set(sos.map((alert) => alert.vehicleId));
    return [
      ...rows.filter((row) => inDanger.has(row.id)).map((row) => ({ ...row, sos: true })),
      ...rows.filter((row) => !inDanger.has(row.id) && row.plate.toLowerCase().includes(text) && matchesSignal(row, filter)),
    ];
  }, [rows, sos, query, filter]);

  // From rows and not from visible: the panel stays open when a filter hides its vehicle.
  const selected = rows.find((row) => row.id === selectedId) ?? null;

  return (
    <div className="fp-livemap">
      {showList && (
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
      )}
      {!phone && (
        <button
          type="button"
          className="fp-livemap__toggle fp-glass"
          ref={liquidGlass}
          aria-label="Vehicle list"
          aria-expanded={showList}
          title={showList ? "Hide the list" : "Show the list"}
          onClick={() => {
            // A filter that nobody sees would hide vehicles of the map.
            setFilter("all");
            toggle();
          }}
        >
          <span className="fp-icon fp-icon--chevron" style={{ maskImage: `url("${chevronIcon}")` }} aria-hidden="true" />
        </button>
      )}
      <LiveMapView rows={visible} connected={connected} selectedId={selectedId} onSelect={setSelectedId} covered={phone ? 0 : PANEL_WIDTH} />
      {selected !== null && (
        <VehicleDetailPanel
          row={selected}
          role={role}
          canShareLinks={canShareLinks}
          hasTrips={hasTrips}
          aboard={aboard}
          floating={!phone}
          accessToken={accessToken}
          onNavigate={onNavigate}
          onClose={() => setSelectedId(null)}
        />
      )}
    </div>
  );
}
