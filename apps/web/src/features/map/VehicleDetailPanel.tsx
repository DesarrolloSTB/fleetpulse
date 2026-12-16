import { StatusBadge } from "@fleetpulse/ui";
import type { Role } from "../../auth/useSession";
import type { VehicleRow } from "../vehicles/vehicleRow";

export interface VehicleDetailPanelProps {
  row: VehicleRow;
  /** Null while the token carries no role; GET /v1/me (FTW-180) will replace this source. */
  role: Role | null;
  onClose: () => void;
}

interface PanelAction {
  label: string;
  /** Hidden for a driver: those screens list the whole account. */
  hiddenForDriver?: boolean;
}

// Placeholders of the Figma summary menu; each one arrives with its own task.
const ACTIONS: readonly PanelAction[] = [
  { label: "Share" },
  { label: "History", hiddenForDriver: true },
  { label: "Alerts" },
  { label: "Statistics", hiddenForDriver: true },
];

/** Engine text; the GPS only reports on or off, and says nothing on some devices (FTW-172). */
function engineText(ignition: boolean | null): string {
  if (ignition === null) return "Not available";
  return ignition ? "On" : "Off";
}

// View: summary of the selected vehicle (Figma "Web · 5 Vehicle detail – Summary"). Read only.
export function VehicleDetailPanel({ row, role, onClose }: VehicleDetailPanelProps) {
  const actions = ACTIONS.filter((action) => !(action.hiddenForDriver && role === "DRIVER"));
  return (
    <aside className="fp-vehicle-panel" aria-label={`Vehicle ${row.plate}`}>
      <header className="fp-vehicle-panel__head">
        <h2 className="fp-vehicle-panel__title">{row.plate}</h2>
        <StatusBadge status={row.status} />
        <button type="button" className="fp-vehicle-panel__close" aria-label="Close" onClick={onClose}>
          ×
        </button>
      </header>
      <dl className="fp-vehicle-panel__facts">
        <div>
          <dt>Model</dt>
          <dd>{row.model}</dd>
        </div>
        <div>
          <dt>Device</dt>
          <dd>{row.deviceType}</dd>
        </div>
        <div>
          <dt>Speed</dt>
          <dd>{row.speed}</dd>
        </div>
        <div>
          <dt>Last position</dt>
          <dd>{row.lastPosition}</dd>
        </div>
        <div>
          <dt>Engine</dt>
          <dd>{engineText(row.ignition)}</dd>
        </div>
      </dl>
      <ul className="fp-vehicle-panel__menu">
        {actions.map((action) => (
          <li key={action.label}>
            {/* Disabled until its task lands: Share FTW-181, the rest Sprint 5 (FTW-189). */}
            <button type="button" className="fp-vehicle-panel__action" disabled>
              {action.label}
            </button>
            <span className="fp-vehicle-panel__soon">Coming soon</span>
          </li>
        ))}
      </ul>
    </aside>
  );
}
