import { Button, StatusBadge } from "@fleetpulse/ui";
import carIcon from "../../assets/car.svg";
import { useSession } from "../../auth/useSession";
import { LiveMapView } from "../map/LiveMapView";
import { NowTab } from "../map/NowTab";
import { MAP_TEXTS } from "../map/texts";
import { VehicleAddress } from "../map/VehicleAddress";
import { useLanguage } from "../shared/language";
import { useMinute } from "../shared/useMinute";
import { SosButton } from "../sos/SosButton";
import { DriverTripCard } from "../trips/DriverTripCard";
import { DrivingCard } from "../trips/DrivingCard";
import type { Sharing } from "../users/permissions";
import { PhoneGpsControls } from "./PhoneGpsControls";
import { VEHICLE_TEXTS } from "./texts";
import type { VehicleListState } from "./useVehicleList";
import { VehicleListView } from "./VehicleListView";
import { isDriving, movementText, type VehicleRow } from "./vehicleRow";

export interface MyVehiclePageProps {
  state: VehicleListState;
  rows: VehicleRow[];
  connected: boolean;
  canShare: Sharing;
  onRetry: () => void;
  onSignIn: () => void;
}

// View: Figma owner-driver "My vehicle" (FTW-183). The API returns only the vehicle of the driver.
export function MyVehiclePage({ state, rows, connected, canShare, onRetry, onSignIn }: MyVehiclePageProps) {
  const [language] = useLanguage();
  const t = VEHICLE_TEXTS[language];
  const map = MAP_TEXTS[language];
  const accessToken = useSession().accessToken ?? "";
  const row = rows[0];
  useMinute();
  // Figma "Android · 8 No vehicle assigned".
  if (state === "empty") {
    return (
      <div className="fp-novehicle">
        <div className="fp-novehicle__body">
          <span className="fp-novehicle__icon">
            <span className="fp-icon" style={{ maskImage: `url("${carIcon}")` }} aria-hidden="true" />
          </span>
          <h2>{t.notAssigned}</h2>
          <p>{t.notAssignedText}</p>
          <Button type="button" variant="secondary" onClick={onRetry}>
            {t.refresh}
          </Button>
        </div>
      </div>
    );
  }
  if (row === undefined) {
    return <VehicleListView variant="cards" state={state} rows={rows} onRetry={onRetry} onSignIn={onSignIn} />;
  }
  return (
    <div className="fp-myvehicle">
      {/* selectedId keeps the map centered on the vehicle while it moves. */}
      <LiveMapView accessToken={accessToken} rows={[row]} connected={connected} selectedId={row.id} />
      <aside className="fp-myvehicle__side" aria-label={map.vehicleName(row.plate)}>
        <SosButton key={row.id} accessToken={accessToken} vehicle={row} className="fp-sos" />
        {isDriving(row) ? (
          <div className="fp-mycard">
            <DrivingCard accessToken={accessToken} row={row} />
          </div>
        ) : (
          <section className="fp-mycard">
            <header className="fp-mycard__head">
              <div>
                <h2 className="fp-mycard__plate">{row.plate}</h2>
                <p className="fp-mycard__model">{row.model}</p>
              </div>
              <StatusBadge status={row.status} label={movementText(row, language)} language={language} />
            </header>
            <VehicleAddress accessToken={accessToken} row={row} />
            <NowTab row={row} />
            <PhoneGpsControls key={row.id} vehicleId={row.id} plate={row.plate} hasGps={row.deviceType !== "PHONE"} />
            <DriverTripCard
              accessToken={accessToken}
              vehicleId={row.id}
              plate={row.plate}
              position={row.position}
              canShare={canShare}
            />
          </section>
        )}
      </aside>
    </div>
  );
}
