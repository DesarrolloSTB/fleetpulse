import { useEffect, useMemo, useState } from "react";
import { liquidGlass, MapSheet, usePhone } from "@fleetpulse/ui";
import chevronIcon from "../../assets/chevron.svg";
import type { Role } from "../../model/user";
import { useTexts } from "../shared/language";
import { LiveTripCard, LiveTripLine, useLiveTrips } from "../trips/LiveTrip";
import { useDetailedLine } from "../trips/useTrips";
import { useOpenSos } from "../sos/useOpenSos";
import type { Sharing } from "../users/permissions";
import type { VehicleListState } from "../vehicles/useVehicleList";
import type { VehicleRow } from "../vehicles/vehicleRow";
import type { Navigate } from "../../shell/menu";
import { useCollapsed } from "../../shell/useCollapsed";
import { usePanelEntry } from "../../shell/usePage";
import { AboardSos } from "./AboardSos";
import { LiveMapView } from "./LiveMapView";
import { LiveVehicleList, type SignalFilter } from "./LiveVehicleList";
import { MAP_TEXTS } from "./texts";
import { VehicleDetailPanel } from "./VehicleDetailPanel";
import { VehicleStreet } from "./VehicleStreet";

/** Vehicle panel and its margin, in pixels. On a phone it is in the card over the map. */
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
  canShare: Sharing;
  /** The Personal plan has no trips. */
  hasTrips: boolean;
  /** The user travels in the vehicle: the panel has the SOS button and the phone GPS. */
  aboard: boolean;
  accessToken: string;
  onNavigate: Navigate;
  /** Plate search of the top bar (Figma screen 4). */
  query: string;
  /** The vehicle that is open at the start, if any (FTW-120). */
  initialId?: string;
  onRetry: () => void;
  onSignIn: () => void;
}

// View model of the live map screen: the selected vehicle, and what the list shows (FTW-178).
export function LiveMapPage({ state, rows, connected, role, canShare, hasTrips, aboard, accessToken, query, initialId, onNavigate, onRetry, onSignIn }: LiveMapPageProps) {
  const t = useTexts(MAP_TEXTS);
  const [selectedId, setSelectedId] = useState<string | null>(initialId ?? null);
  const [filter, setFilter] = useState<SignalFilter>("all");
  const phone = usePhone();
  const [collapsed, toggle] = useCollapsed("vehicles");
  const showList = !phone && !collapsed;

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
  usePanelEntry(selected !== null, () => setSelectedId(null));

  const trips = useLiveTrips(accessToken, hasTrips);
  const trip = selected ? trips.get(selected.id) : undefined;
  const detail = useDetailedLine(accessToken, trip?.now);

  const list = (
    <LiveVehicleList
      filter={filter}
      onFilter={setFilter}
      state={state}
      rows={visible}
      onRetry={onRetry}
      onSignIn={onSignIn}
      selectedId={selectedId}
      onSelect={setSelectedId}
      place={(row) => <VehicleStreet accessToken={accessToken} row={row} />}
      note={(row) => {
        const going = trips.get(row.id);
        return going && <LiveTripLine trip={going} position={row.position} />;
      }}
    />
  );
  const panel = selected && (
    <VehicleDetailPanel
      row={selected}
      role={role}
      canShare={canShare}
      hasTrips={hasTrips}
      trip={trip && <LiveTripCard trip={trip} position={selected.position} />}
      aboard={aboard}
      floating={!phone}
      accessToken={accessToken}
      onNavigate={onNavigate}
      onClose={() => setSelectedId(null)}
    />
  );
  const map = (
    <LiveMapView accessToken={accessToken} trips={trips} rows={visible} connected={connected} selectedId={selectedId} onSelect={setSelectedId} route={trip?.line} detail={detail} covered={phone ? 0 : PANEL_WIDTH} />
  );
  return (
    <div className={phone ? "fp-livemap fp-under-sheet" : "fp-livemap"}>
      {showList && (
        <aside className="fp-livemap__list" aria-label={t.vehicleList}>
          {list}
        </aside>
      )}
      {!phone && (
        <button
          type="button"
          className="fp-livemap__toggle fp-glass"
          ref={liquidGlass}
          aria-label={t.vehicleList}
          aria-expanded={showList}
          title={showList ? t.hideList : t.showList}
          onClick={() => {
            // A filter that nobody sees would hide vehicles of the map.
            setFilter("all");
            toggle();
          }}
        >
          <span className="fp-icon fp-icon--chevron" style={{ maskImage: `url("${chevronIcon}")` }} aria-hidden="true" />
        </button>
      )}
      {phone ? (
        <MapSheet label={selected ? t.vehicle : t.vehicleList} view={selected?.id ?? "list"} map={map}>
          {panel ?? (
            <>
              {aboard && <AboardSos rows={rows} accessToken={accessToken} />}
              {list}
            </>
          )}
        </MapSheet>
      ) : (
        <>
          {map}
          {panel}
        </>
      )}
    </div>
  );
}
