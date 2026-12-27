import { Button, StatusBadge } from "@fleetpulse/ui";
import batteryIcon from "../../assets/battery.svg";
import carIcon from "../../assets/car.svg";
import gaugeIcon from "../../assets/gauge.svg";
import historyIcon from "../../assets/history.svg";
import powerIcon from "../../assets/power.svg";
import { useSession } from "../../auth/useSession";
import { LiveMapView } from "../map/LiveMapView";
import { MAP_TEXTS } from "../map/texts";
import { useLanguage } from "../shared/language";
import { SosButton } from "../sos/SosButton";
import { DriverTripCard } from "../trips/DriverTripCard";
import { PhoneGpsControls } from "./PhoneGpsControls";
import { VEHICLE_TEXTS } from "./texts";
import type { VehicleListState } from "./useVehicleList";
import { VehicleListView } from "./VehicleListView";
import { engineText, movementText, type VehicleRow } from "./vehicleRow";

export interface MyVehiclePageProps {
  state: VehicleListState;
  rows: VehicleRow[];
  connected: boolean;
  /** From GET /v1/me: shown under the plate, as in Figma "Hino 500 · Luis Mena". */
  driverName: string;
  canShareLinks: boolean;
  canAddTrips?: boolean;
  onRetry: () => void;
  onSignIn: () => void;
}

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

// View: Figma owner-driver "My vehicle" (FTW-183). The API returns only the vehicle of the driver.
export function MyVehiclePage({ state, rows, connected, driverName, canShareLinks, canAddTrips, onRetry, onSignIn }: MyVehiclePageProps) {
  const [language] = useLanguage();
  const t = VEHICLE_TEXTS[language];
  const map = MAP_TEXTS[language];
  const accessToken = useSession().accessToken ?? "";
  const row = rows[0];
  // Figma "Android · 8 No vehicle assigned".
  if (state === "empty") {
    return (
      <div className="fp-novehicle">
        <div className="fp-novehicle__body">
          <span className="fp-novehicle__icon">
            <Icon src={carIcon} />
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
  const facts = [
    { icon: gaugeIcon, label: t.speed, value: row.speed },
    // A phone knows nothing about the engine.
    ...(row.deviceType === "PHONE" ? [] : [{ icon: powerIcon, label: map.engine, value: engineText(row.ignition, language) }]),
    { icon: batteryIcon, label: map.battery, value: row.battery },
    { icon: historyIcon, label: t.lastReport, value: row.lastPosition },
  ];
  return (
    <div className="fp-myvehicle">
      {/* selectedId keeps the map centered on the vehicle while it moves. */}
      <LiveMapView rows={[row]} connected={connected} selectedId={row.id} />
      <aside className="fp-myvehicle__side" aria-label={map.vehicleName(row.plate)}>
        <SosButton key={row.id} accessToken={accessToken} vehicle={row} className="fp-sos" />
        <section className="fp-mycard">
          <header className="fp-mycard__head">
            <div>
              <h2 className="fp-mycard__plate">{row.plate}</h2>
              <p className="fp-mycard__model">
                {row.model} · {driverName}
              </p>
            </div>
            <StatusBadge status={row.status} label={movementText(row, language)} language={language} />
          </header>
          <PhoneGpsControls key={row.id} vehicleId={row.id} plate={row.plate} hasGps={row.deviceType !== "PHONE"} />
          <dl className="fp-mycard__facts">
            {facts.map((fact) => (
              <div key={fact.label} className="fp-mycard__fact">
                <dt>
                  <Icon src={fact.icon} />
                  {fact.label}
                </dt>
                <dd>{fact.value}</dd>
              </div>
            ))}
          </dl>
          <DriverTripCard
            accessToken={accessToken}
            vehicleId={row.id}
            plate={row.plate}
            position={row.position}
            canShareLinks={canShareLinks}
            canAddTrips={canAddTrips}
          />
        </section>
      </aside>
    </div>
  );
}
