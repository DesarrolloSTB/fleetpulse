import { useState } from "react";
import { StatusBadge, liquidGlass } from "@fleetpulse/ui";
import bellIcon from "../../assets/bell.svg";
import chartIcon from "../../assets/chart.svg";
import historyIcon from "../../assets/history.svg";
import shareIcon from "../../assets/share.svg";
import type { Role } from "../../model/user";
import type { Navigate } from "../../shell/menu";
import { SosButton } from "../sos/SosButton";
import { PhoneGpsControls } from "../vehicles/PhoneGpsControls";
import { engineText, signalText, type VehicleRow } from "../vehicles/vehicleRow";
import { ShareDialog } from "./ShareDialog";
import { StatsDialog } from "./StatsDialog";

export interface VehicleDetailPanelProps {
  row: VehicleRow;
  /** From GET /v1/me (FTW-182). */
  role: Role | null;
  /** From GET /v1/me (FTW-180): gates the Share button of the dialog (FTW-181). */
  canShareLinks: boolean;
  /** The user travels in the vehicle: the SOS button (FTW-187) and, in the Android app, the phone GPS (FTW-194). */
  aboard: boolean;
  /** On a computer it floats over the map in glass. On a phone it is a normal card under the map. */
  floating: boolean;
  accessToken: string;
  onNavigate: Navigate;
  onClose: () => void;
}

// View: summary of the selected vehicle (Figma "Web · 5 Vehicle detail – Summary"). Read only,
// except Share, which opens the share dialog when the user may share links (FTW-181).
export function VehicleDetailPanel({ row, role, canShareLinks, aboard, floating, accessToken, onNavigate, onClose }: VehicleDetailPanelProps) {
  const [open, setOpen] = useState<"share" | "stats" | null>(null);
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
          <div>
            <dt>GPS signal</dt>
            <dd>{signalText(row.gpsSignal)}</dd>
          </div>
          {row.deviceType !== "PHONE" && (
            <div>
              <dt>Mobile signal</dt>
              <dd>{signalText(row.mobileSignal)}</dd>
            </div>
          )}
        </dl>
        {aboard && <PhoneGpsControls key={row.id} vehicleId={row.id} plate={row.plate} hasGps={row.deviceType !== "PHONE"} />}
        {aboard && <SosButton key={`sos ${row.id}`} accessToken={accessToken} vehicle={row} className="fp-sos fp-sos--wide" />}
        <ul className="fp-vehicle-panel__menu">
          {/* Only with "Can share links" (GET /v1/me); the API checks it again. */}
          {canShareLinks && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => setOpen("share")}>
                <span className="fp-icon" style={{ maskImage: `url("${shareIcon}")` }} aria-hidden="true" />
                Share
              </button>
            </li>
          )}
          {(role === "VEHICLE_OWNER" || role === "ACCOUNT_ADMIN") && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => onNavigate("history", row.id)}>
                <span className="fp-icon" style={{ maskImage: `url("${historyIcon}")` }} aria-hidden="true" />
                History
              </button>
            </li>
          )}
          <li>
            <button type="button" className="fp-vehicle-panel__action" onClick={() => onNavigate("alerts", row.id)}>
              <span className="fp-icon" style={{ maskImage: `url("${bellIcon}")` }} aria-hidden="true" />
              Alerts
            </button>
          </li>
          {(role === "VEHICLE_OWNER" || role === "ACCOUNT_ADMIN") && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => setOpen("stats")}>
                <span className="fp-icon" style={{ maskImage: `url("${chartIcon}")` }} aria-hidden="true" />
                Statistics
              </button>
            </li>
          )}
        </ul>
      </aside>
      {/* Outside the panel: glass would keep the dialogs inside it. */}
      {open === "share" && (
        <ShareDialog vehicleId={row.id} plate={row.plate} accessToken={accessToken} onClose={() => setOpen(null)} />
      )}
      {open === "stats" && (
        <StatsDialog vehicleId={row.id} plate={row.plate} accessToken={accessToken} onClose={() => setOpen(null)} />
      )}
    </>
  );
}
