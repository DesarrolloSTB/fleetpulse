import { useState, type ReactNode } from "react";
import { GlassPicker, StatusBadge, liquidGlass } from "@fleetpulse/ui";
import bellIcon from "../../assets/bell.svg";
import chartIcon from "../../assets/chart.svg";
import historyIcon from "../../assets/history.svg";
import shareIcon from "../../assets/share.svg";
import type { Role } from "../../model/user";
import type { Navigate } from "../../shell/menu";
import { useLanguage } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { SosButton } from "../sos/SosButton";
import type { Sharing } from "../users/permissions";
import { PhoneGpsControls } from "../vehicles/PhoneGpsControls";
import { movementText, type VehicleRow } from "../vehicles/vehicleRow";
import { DeviceRows } from "./DeviceRows";
import { NowTab } from "./NowTab";
import { ShareDialog } from "./ShareDialog";
import { StatsDialog } from "./StatsDialog";
import { MAP_TEXTS } from "./texts";
import { TodayTab } from "./TodayTab";
import { VehicleAddress } from "./VehicleAddress";
import { WatchSwitch } from "./WatchSwitch";

export interface VehicleDetailPanelProps {
  row: VehicleRow;
  /** From GET /v1/me (FTW-182). */
  role: Role | null;
  /** From GET /v1/me: which links the user can send (FTW-345). */
  canShare: Sharing;
  /** The Personal plan has no trips. */
  hasTrips: boolean;
  /** The trip that the vehicle does now, if any (FTW-333). */
  trip?: ReactNode;
  /** The user travels in the vehicle: the SOS button (FTW-187) and, in the Android app, the phone GPS (FTW-194). */
  aboard: boolean;
  /** On a computer it floats over the map in glass. On a phone it is a normal card under the map. */
  floating: boolean;
  accessToken: string;
  onNavigate: Navigate;
  onClose: () => void;
}

// View: the selected vehicle, now and today (FTW-312). Share opens its dialog when the user may share links (FTW-181).
export function VehicleDetailPanel({ row, role, canShare, hasTrips, trip, aboard, floating, accessToken, onNavigate, onClose }: VehicleDetailPanelProps) {
  const [language] = useLanguage();
  const t = MAP_TEXTS[language];
  const [open, setOpen] = useState<"share" | "stats" | null>(null);
  const [tab, setTab] = useState<"now" | "today">("now");
  // The driver sees neither the past nor the statistics of the vehicle, and cannot watch it.
  const manages = role === "VEHICLE_OWNER" || role === "ACCOUNT_ADMIN";
  return (
    <>
      <aside className={`fp-vehicle-panel${floating ? " fp-glass" : ""}`} ref={floating ? liquidGlass : undefined} aria-label={t.vehicleName(row.plate)}>
        <header className="fp-vehicle-panel__head">
          <h2 className="fp-vehicle-panel__title">{row.plate}</h2>
          <StatusBadge status={row.status} label={movementText(row, language)} language={language} />
          <button type="button" className="fp-vehicle-panel__close" aria-label={SHARED_TEXTS[language].close} onClick={onClose}>
            ×
          </button>
        </header>
        <VehicleAddress accessToken={accessToken} row={row} />
        {manages && (
          <GlassPicker
            label={t.data}
            options={[
              { value: "now", label: t.now },
              { value: "today", label: t.today },
            ]}
            value={tab}
            onChange={setTab}
          />
        )}
        {manages && tab === "today" ? <TodayTab row={row} hasTrips={hasTrips} accessToken={accessToken} /> : <NowTab row={row} />}
        {manages && tab === "now" && row.devices && <DeviceRows devices={row.devices} />}
        {tab === "now" && trip}
        {manages && tab === "now" && row.deviceType === "GT06" && (
          <WatchSwitch key={row.id} vehicleId={row.id} since={row.watchSince} accessToken={accessToken} />
        )}
        {aboard && <PhoneGpsControls key={`phone ${row.id}`} vehicleId={row.id} plate={row.plate} hasGps={row.deviceType !== "PHONE"} />}
        {aboard && <SosButton key={`sos ${row.id}`} accessToken={accessToken} vehicle={row} className="fp-sos fp-sos--wide" />}
        <ul className="fp-vehicle-panel__menu">
          {/* The API checks it again. */}
          {(canShare.customer || canShare.personal) && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => setOpen("share")}>
                <span className="fp-icon" style={{ maskImage: `url("${shareIcon}")` }} aria-hidden="true" />
                {t.share}
              </button>
            </li>
          )}
          {manages && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => onNavigate("history", row.id)}>
                <span className="fp-icon" style={{ maskImage: `url("${historyIcon}")` }} aria-hidden="true" />
                {t.history}
              </button>
            </li>
          )}
          <li>
            <button type="button" className="fp-vehicle-panel__action" onClick={() => onNavigate("alerts", row.id)}>
              <span className="fp-icon" style={{ maskImage: `url("${bellIcon}")` }} aria-hidden="true" />
              {t.alerts}
            </button>
          </li>
          {manages && (
            <li>
              <button type="button" className="fp-vehicle-panel__action" onClick={() => setOpen("stats")}>
                <span className="fp-icon" style={{ maskImage: `url("${chartIcon}")` }} aria-hidden="true" />
                {t.statistics}
              </button>
            </li>
          )}
        </ul>
      </aside>
      {/* Outside the panel: glass would keep the dialogs inside it. */}
      {open === "share" && (
        <ShareDialog vehicleId={row.id} plate={row.plate} canShare={canShare} accessToken={accessToken} onClose={() => setOpen(null)} />
      )}
      {open === "stats" && (
        <StatsDialog vehicleId={row.id} plate={row.plate} accessToken={accessToken} onClose={() => setOpen(null)} />
      )}
    </>
  );
}
