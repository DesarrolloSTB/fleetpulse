import { Button, StatusBadge } from "@fleetpulse/ui";
import alertIcon from "../../assets/alert.svg";
import batteryIcon from "../../assets/battery.svg";
import carIcon from "../../assets/car.svg";
import gaugeIcon from "../../assets/gauge.svg";
import historyIcon from "../../assets/history.svg";
import powerIcon from "../../assets/power.svg";
import { useSession } from "../../auth/useSession";
import { LiveMapView } from "../map/LiveMapView";
import { DriverTripCard } from "../trips/DriverTripCard";
import { PhoneGpsControls } from "./PhoneGpsControls";
import type { VehicleListState } from "./useVehicleList";
import { VehicleListView } from "./VehicleListView";
import { engineText, type VehicleRow } from "./vehicleRow";

export interface MyVehiclePageProps {
  state: VehicleListState;
  rows: VehicleRow[];
  connected: boolean;
  /** From GET /v1/me: shown under the plate, as in Figma "Hino 500 · Luis Mena". */
  driverName: string;
  canShareLinks: boolean;
  onRetry: () => void;
  onSignIn: () => void;
}

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

// View: Figma owner-driver "My vehicle" (FTW-183). The API returns only the vehicle of the driver.
export function MyVehiclePage({ state, rows, connected, driverName, canShareLinks, onRetry, onSignIn }: MyVehiclePageProps) {
  const accessToken = useSession().accessToken ?? "";
  const row = rows[0];
  // Figma "Android · 8 No vehicle assigned".
  if (state === "empty") {
    return (
      <div className="fp-novehicle">
        <p className="fp-phone-title" aria-hidden="true">
          My vehicle
        </p>
        <div className="fp-novehicle__body">
          <span className="fp-novehicle__icon">
            <Icon src={carIcon} />
          </span>
          <h2>No vehicle assigned</h2>
          <p>Your account does not have a vehicle yet. Ask your account admin to assign one to you.</p>
          <Button type="button" variant="secondary" onClick={onRetry}>
            Refresh
          </Button>
        </div>
      </div>
    );
  }
  if (row === undefined) {
    return <VehicleListView variant="cards" state={state} rows={rows} onRetry={onRetry} onSignIn={onSignIn} />;
  }
  const facts = [
    { icon: gaugeIcon, label: "Speed", value: row.speed },
    { icon: powerIcon, label: "Engine", value: engineText(row.ignition) },
    { icon: batteryIcon, label: "Battery", value: row.battery },
    { icon: historyIcon, label: "Last report", value: row.lastPosition },
  ];
  return (
    <div className="fp-myvehicle">
      {/* selectedId keeps the map centered on the vehicle while it moves. */}
      <LiveMapView rows={[row]} connected={connected} selectedId={row.id} />
      <aside className="fp-myvehicle__side" aria-label={`Vehicle ${row.plate}`}>
        {/* The place of the SOS button is kept; it works with FTW-187 (Sprint 5). */}
        <button type="button" className="fp-sos" disabled>
          <Icon src={alertIcon} />
          SOS
        </button>
        <section className="fp-mycard">
          <header className="fp-mycard__head">
            <div>
              <h2 className="fp-mycard__plate">{row.plate}</h2>
              <p className="fp-mycard__model">
                {row.model} · {driverName}
              </p>
            </div>
            <StatusBadge status={row.status} />
          </header>
          <PhoneGpsControls key={row.id} vehicleId={row.id} plate={row.plate} />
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
            position={row.position}
            canShareLinks={canShareLinks}
          />
        </section>
      </aside>
    </div>
  );
}
