import { useEffect, useMemo, useState } from "react";
import type { Role } from "../../auth/useSession";
import { VehicleListView } from "../vehicles/VehicleListView";
import type { VehicleListState } from "../vehicles/useVehicleList";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LiveMapView } from "./LiveMapView";
import { VehicleDetailPanel } from "./VehicleDetailPanel";

export type SignalFilter = "all" | "online" | "no-signal";

const FILTERS: readonly { id: SignalFilter; label: string }[] = [
  { id: "all", label: "All" },
  { id: "online", label: "Online" },
  { id: "no-signal", label: "No signal" },
];

/** "No signal" is every vehicle that is not online, including the ones that never reported. */
function matchesSignal(row: VehicleRow, filter: SignalFilter): boolean {
  if (filter === "all") return true;
  return filter === "online" ? row.status === "online" : row.status !== "online";
}

export interface LiveMapPageProps {
  state: VehicleListState;
  rows: VehicleRow[];
  connected: boolean;
  role: Role | null;
  onRetry: () => void;
  onSignIn: () => void;
}

// View model of the live map screen: the selected vehicle, and what the list shows (FTW-178).
export function LiveMapPage({ state, rows, connected, role, onRetry, onSignIn }: LiveMapPageProps) {
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<SignalFilter>("all");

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
        <h2 className="fp-livemap__heading">Vehicles ({rows.length})</h2>
        <div className="fp-livemap__filters">
          <input
            type="search"
            className="fp-input"
            aria-label="Search by plate"
            placeholder="Search by plate"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <div className="fp-segmented" role="group" aria-label="Signal filter">
            {FILTERS.map(({ id, label }) => (
              <button
                key={id}
                type="button"
                className="fp-segmented__item"
                aria-pressed={filter === id}
                onClick={() => setFilter(id)}
              >
                {label}
              </button>
            ))}
          </div>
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
      <LiveMapView rows={visible} connected={connected} selectedId={selectedId} onSelect={setSelectedId} />
      {selected !== null && (
        <VehicleDetailPanel row={selected} role={role} onClose={() => setSelectedId(null)} />
      )}
    </div>
  );
}
