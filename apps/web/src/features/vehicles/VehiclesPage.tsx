import { useState } from "react";
import type { Me } from "../../model/user";
import type { VehicleState } from "../../model/vehicle";
import { TopBar } from "../../shell/TopBar";
import type { Navigate, Page } from "../../shell/menu";
import { AlertsBell } from "../alerts/AlertsBell";
import { FleetCounters } from "../map/FleetCounters";
import { LiveMapPage } from "../map/LiveMapPage";
import { useLivePositions } from "../map/useLivePositions";
import { useLanguage } from "../shared/language";
import { isAboard, sharingOf } from "../users/permissions";
import { MyVehiclePage } from "./MyVehiclePage";
import { VEHICLE_TEXTS } from "./texts";
import { VehiclesScreen } from "./VehiclesScreen";
import { useVehicleList } from "./useVehicleList";

interface VehiclesPageProps {
  page: Page;
  title: string;
  accessToken: string;
  me: Me;
  /** The vehicle that the map opens with, if any. */
  vehicleId?: string;
  onSignIn: () => void;
  onNavigate: Navigate;
}

// Figma operator app screens 4 (Live map) and 11 (Vehicles), both fed by the same hooks.
export function VehiclesPage({ page, title, accessToken, me, vehicleId, onSignIn, onNavigate }: VehiclesPageProps) {
  const [language] = useLanguage();
  const t = VEHICLE_TEXTS[language];
  const [vehicleState, setVehicleState] = useState<VehicleState>("ACTIVE");
  const [query, setQuery] = useState("");
  const isAdmin = me.role === "ACCOUNT_ADMIN";
  const activeFilter: VehicleState = page === "vehicles" && isAdmin ? vehicleState : "ACTIVE";
  const vehicles = useVehicleList(accessToken, activeFilter);
  // The server refuses the live channel of an archived vehicle and closes the socket.
  const connected = useLivePositions(accessToken, activeFilter === "ACTIVE" ? vehicles.rows.map((row) => row.id) : []);
  // Fleet counters only for the account admin of Fleet or Business (FTW-182).
  const withCounters = isAdmin && me.plan !== "PERSONAL";
  if (me.role === "DRIVER") {
    return (
      <MyVehiclePage
        state={vehicles.state}
        rows={vehicles.rows}
        connected={connected}
        canShare={sharingOf(me)}
        onRetry={vehicles.retry}
        onSignIn={onSignIn}
      />
    );
  }
  if (page === "vehicles") {
    return (
      <VehiclesScreen
        title={title}
        accessToken={accessToken}
        me={me}
        vehicles={vehicles}
        filter={activeFilter}
        onFilter={setVehicleState}
        onSignIn={onSignIn}
        onNavigate={onNavigate}
      />
    );
  }
  return (
    <>
      <TopBar title={title}>
        <input
          type="search"
          className="fp-input fp-topbar__search"
          aria-label={t.searchLabel}
          placeholder={t.search}
          value={query}
          onChange={(event) => setQuery(event.target.value)}
        />
        {withCounters && <FleetCounters accessToken={accessToken} />}
        <AlertsBell accessToken={accessToken} onNavigate={onNavigate} />
      </TopBar>
      <LiveMapPage
        state={vehicles.state}
        rows={vehicles.rows}
        connected={connected}
        role={me.role}
        canShare={sharingOf(me)}
        hasTrips={me.plan !== "PERSONAL"}
        aboard={isAboard(me)}
        accessToken={accessToken}
        query={query}
        initialId={vehicleId}
        onNavigate={onNavigate}
        onRetry={vehicles.retry}
        onSignIn={onSignIn}
      />
    </>
  );
}
