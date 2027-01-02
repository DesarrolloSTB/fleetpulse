import { Button } from "@fleetpulse/ui";
import plusIcon from "../../assets/plus.svg";
import { RoutePath } from "../routes/RoutePath";
import type { Line } from "../map/lines";
import { placeLabel } from "../shared/format";
import { useTexts } from "../shared/language";
import { OpenCard } from "../shared/OpenCard";
import { ArriveSlide } from "./ArriveSlide";
import { TRIP_TEXTS } from "./texts";
import type { CardAction } from "./useTrips";
import { TripMenu } from "./TripMenu";
import { TripProgress } from "./TripProgress";
import type { TripStep, VehicleTrips } from "./vehicleTrips";

export interface VehicleTripsCardProps {
  accessToken: string;
  vehicle: VehicleTrips;
  color: string;
  /** Planned line of the trip of now, and where the vehicle is. */
  line?: Line;
  position: [number, number] | null;
  /** The list of the trips that wait: the first of them has the title of the card. */
  planned: boolean;
  open: boolean;
  onToggle: () => void;
  /** Without them the trips are only to read (FTW-343). */
  actions?: {
    run: (step: TripStep, action: CardAction) => void;
    change?: (step: TripStep) => void;
    share?: (step: TripStep) => void;
    add: () => void;
  };
}

/** A driver adds trips without a customer (FTW-334). */
export const customerLabel = ({ trip }: TripStep, t: (typeof TRIP_TEXTS)["en"]) =>
  trip.customerName ?? (trip.addedBy ? t.addedBy(trip.addedBy) : t.withoutCustomer);

// View: one vehicle with its trip of now and the next ones, in order (FTW-330).
export function VehicleTripsCard({ accessToken, vehicle, color, line, position, planned, open, onToggle, actions }: VehicleTripsCardProps) {
  const t = useTexts(TRIP_TEXTS);
  const { plate, now, next, between } = vehicle;
  const [first] = next;
  // An open card already has the ones that wait below.
  const title = planned ? (open ? undefined : first) : now;
  const later = open ? [] : planned ? next.slice(1) : next;
  const summary = (
    <>
      {title && (
        <>
          <b><RoutePath route={title.trip} /></b>
          <span>{customerLabel(title, t)}</span>
        </>
      )}
      {now && (planned ? <small>{t.now}: <RoutePath route={now.trip} /></small> : line && line.length > 1 && <TripProgress line={line} position={position} expectedArrival={now.trip.expectedArrival} />)}
      {between && first && <span>{t.startsAlone(placeLabel(first.trip.origin))}</span>}
      {later[0] && (
        <small>
          {planned ? t.after : t.next}: <RoutePath route={later[0].trip} />
          {later.length > 1 && t.more(later.length - 1)}
        </small>
      )}
    </>
  );
  return (
    <OpenCard open={open} onToggle={onToggle} color={color} title={plate} summary={summary}>
      {actions && !planned && (
        <div className="fp-trip-now">
          <ArriveSlide accessToken={accessToken} step={now} position={position} />
          {now && <TripMenu step={now} onAction={actions.run} onChange={actions.change} onShare={actions.share} />}
        </div>
      )}
      {next.length > 0 && (
        <ol className="fp-next-trips" aria-label={t.nextOf(plate)}>
          {next.map((step, index) => (
            <li key={step.trip.id}>
              <div className="fp-next-trips__path">
                <b><RoutePath route={step.trip} /></b>
                <small>{customerLabel(step, t)}</small>
              </div>
              {actions && (
                <div className="fp-actions">
                  {index === 0 && !now && (
                    <Button type="button" onClick={() => actions.run(step, "start")}>{t.startTrip}</Button>
                  )}
                  <TripMenu step={step} onAction={actions.run} onChange={actions.change} onShare={actions.share} />
                </div>
              )}
            </li>
          ))}
        </ol>
      )}
      {actions && (
        <button type="button" className="fp-add" onClick={actions.add}>
          <span className="fp-icon" style={{ maskImage: `url("${plusIcon}")` }} aria-hidden="true" />
          {t.addTrip}
        </button>
      )}
    </OpenCard>
  );
}
