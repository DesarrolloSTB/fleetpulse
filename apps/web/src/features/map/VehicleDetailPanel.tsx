import { useState } from "react";
import { StatusBadge, liquidGlass } from "@fleetpulse/ui";
import type { Role } from "../../model/user";
import type { Navigate } from "../../shell/menu";
import { PhoneGpsControls } from "../vehicles/PhoneGpsControls";
import { engineText, type VehicleRow } from "../vehicles/vehicleRow";
import { ShareDialog } from "./ShareDialog";

export interface VehicleDetailPanelProps {
  row: VehicleRow;
  /** From GET /v1/me (FTW-182). */
  role: Role | null;
  /** From GET /v1/me (FTW-180): gates the Share button of the dialog (FTW-181). */
  canShareLinks: boolean;
  /** The user can turn this phone into the GPS of the vehicle (FTW-194). Only the Android app shows it. */
  canUsePhoneGps: boolean;
  /** On a computer it floats over the map in glass. On a phone it is a normal card under the map. */
  floating: boolean;
  accessToken: string;
  onNavigate: Navigate;
  onClose: () => void;
}

interface PanelAction {
  label: string;
  /** Hidden for a driver: those screens list the whole account. */
  hiddenForDriver?: boolean;
}

// Placeholders of the Figma summary menu; each one arrives with its own task.
const ACTIONS: readonly PanelAction[] = [
  { label: "Alerts" },
  { label: "Statistics", hiddenForDriver: true },
];

// View: summary of the selected vehicle (Figma "Web · 5 Vehicle detail – Summary"). Read only,
// except Share, which opens the share dialog when the user may share links (FTW-181).
export function VehicleDetailPanel({ row, role, canShareLinks, canUsePhoneGps, floating, accessToken, onNavigate, onClose }: VehicleDetailPanelProps) {
  const [sharing, setSharing] = useState(false);
  const actions = ACTIONS.filter((action) => !(action.hiddenForDriver && role === "DRIVER"));
  return (
    <>
      <aside className={`fp-vehicle-panel${floating ? " fp-glass" : ""}`} ref={floating ? liquidGlass : undefined} aria-label={`Vehicle ${row.plate}`}>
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
          {row.stoppedAt && <div><dt>Tracking stopped</dt><dd>{row.stoppedAt}</dd></div>}
          <div>
            <dt>Engine</dt>
            <dd>{engineText(row.ignition)}</dd>
          </div>
          <div>
            <dt>Battery</dt>
            <dd>{row.battery}</dd>
          </div>
        </dl>
        {canUsePhoneGps && <PhoneGpsControls key={row.id} vehicleId={row.id} plate={row.plate} />}
        <ul className="fp-vehicle-panel__menu">
          {/* Only with "Can share links" (GET /v1/me); the API checks it again. */}
          {canShareLinks && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => setSharing(true)}>
                Share
              </button>
            </li>
          )}
          {(role === "VEHICLE_OWNER" || role === "ACCOUNT_ADMIN") && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => onNavigate("history", row.id)}>
                History
              </button>
            </li>
          )}
          {actions.map((action) => (
            <li key={action.label}>
              <button
                type="button"
                className="fp-vehicle-panel__action"
                disabled={action.label !== "Alerts"}
                onClick={() => action.label === "Alerts" && onNavigate("alerts")}
              >
                {action.label}
              </button>
              {action.label !== "Alerts" && <span className="fp-vehicle-panel__soon">Coming soon</span>}
            </li>
          ))}
        </ul>
      </aside>
      {/* Outside the panel: glass would keep the dialog inside it. */}
      {sharing && (
        <ShareDialog
          vehicleId={row.id}
          plate={row.plate}
          accessToken={accessToken}
          onClose={() => setSharing(false)}
        />
      )}
    </>
  );
}
