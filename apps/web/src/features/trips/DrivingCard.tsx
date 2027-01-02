import { WayMark } from "@fleetpulse/ui";
import alertIcon from "../../assets/alert.svg";
import type { Line } from "../map/lines";
import { batteryTone } from "../map/rowFacts";
import { MAP_TEXTS } from "../map/texts";
import { placeLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { VEHICLE_TEXTS } from "../vehicles/texts";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { ArriveSlide } from "./ArriveSlide";
import { TRIP_TEXTS } from "./texts";
import { timeLeft, useDriven } from "./TripProgress";
import { useOpenTrips, useTripLines } from "./useTrips";
import "./drivingCard.css";

const NO_LINE: Line = [];

/** View: what the driver needs while the vehicle moves, big and nothing more. A problem is the only other thing (FTW-377). */
export function DrivingCard({ accessToken, row }: { accessToken: string; row: VehicleRow }) {
  const [language] = useLanguage();
  const t = TRIP_TEXTS[language];
  const now = useOpenTrips(accessToken, { enabled: accessToken !== "" }).data?.find(({ vehicleId }) => vehicleId === row.id)?.now;
  const line = useTripLines(accessToken, now ? [now] : [])?.get(now?.trip.id ?? "") ?? NO_LINE;
  const { share, left } = useDriven(line, row.position);
  const time = timeLeft(now?.trip.expectedArrival);
  const kmh = row.kmh === undefined ? undefined : Math.round(row.kmh);
  const over = kmh !== undefined && row.speedLimit !== undefined && kmh > row.speedLimit;
  const power = batteryTone(row.battery, VEHICLE_TEXTS[language].noPower);

  return (
    <section className="fp-driving" aria-label={t.driving}>
      <div className="fp-driving__speed">
        <p className={over ? "fp-driving__over" : undefined}>
          <strong>{kmh ?? "—"}</strong> km/h
          {over && <span className="fp-icon" role="img" aria-label={t.overLimit} style={{ maskImage: `url("${alertIcon}")` }} />}
        </p>
        {row.speedLimit !== undefined && (
          <span className="fp-driving__limit" role="img" aria-label={t.limit(row.speedLimit)}>
            {row.speedLimit}
          </span>
        )}
      </div>
      {now && (
        <div className="fp-driving__way">
          <h2>
            <WayMark /> {placeLabel(now.trip.destination)}
          </h2>
          {line.length > 1 && (
            <>
              <p>
                <strong>{left} km</strong>
                {time && ` · ${time}`}
              </p>
              <progress value={share} max={1} aria-label={t.progress} />
            </>
          )}
        </div>
      )}
      {(power === "warning" || power === "danger") && (
        <p className={`fp-driving__problem fp-driving__problem--${power}`}>
          <span className="fp-icon" style={{ maskImage: `url("${alertIcon}")` }} aria-hidden="true" />
          {MAP_TEXTS[language].battery}: {row.battery}
        </p>
      )}
      <ArriveSlide accessToken={accessToken} step={now} position={row.position} />
    </section>
  );
}
