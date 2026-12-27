import { Button } from "@fleetpulse/ui";
import { pathLabel } from "../routes/routeDraft";
import type { Line } from "../map/lines";
import { placeLabel } from "../shared/format";
import { useTexts } from "../shared/language";
import { OpenCard } from "../shared/OpenCard";
import { TRIP_TEXTS } from "./texts";
import type { TripAction } from "./useTrips";
import { TripMenu } from "./TripMenu";
import { TripProgress } from "./TripProgress";
import type { TripStep, VehicleTrips } from "./vehicleTrips";

export interface VehicleTripsCardProps {
  vehicle: VehicleTrips;
  color: string;
  /** Planned line of the trip of now, and where the vehicle is. */
  line?: Line;
  position: [number, number] | null;
  /** The list of the trips that wait: the first of them has the title of the card. */
  planned: boolean;
  open: boolean;
  onToggle: () => void;
  onAction: (step: TripStep, action: TripAction) => void;
  onShare: (step: TripStep) => void;
  onAdd: () => void;
}

/** A driver adds trips without a customer (FTW-334). */
export const customerLabel = ({ trip }: TripStep, t: (typeof TRIP_TEXTS)["en"]) =>
  trip.customerName ?? (trip.addedBy ? t.addedBy(trip.addedBy) : t.withoutCustomer);

// View: one vehicle with its trip of now and the next ones, in order (FTW-330).
export function VehicleTripsCard({ vehicle, color, line, position, planned, open, onToggle, onAction, onShare, onAdd }: VehicleTripsCardProps) {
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
          <b>{pathLabel(title.trip)}</b>
          <span>{customerLabel(title, t)}</span>
        </>
      )}
      {now && (planned ? <small>{t.now}: {pathLabel(now.trip)}</small> : line && line.length > 1 && <TripProgress line={line} position={position} />)}
      {between && first && <span>{t.startsAlone(placeLabel(first.trip.origin))}</span>}
      {later[0] && (
        <small>
          {planned ? t.after : t.next}: {pathLabel(later[0].trip)}
          {later.length > 1 && t.more(later.length - 1)}
        </small>
      )}
    </>
  );
  return (
    <OpenCard open={open} onToggle={onToggle} color={color} title={plate} summary={summary}>
      {now && !planned && (
        <div className="fp-actions">
          <Button type="button" onClick={() => onAction(now, "arrive")}>{t.markArrived}</Button>
          <TripMenu step={now} onAction={onAction} onShare={onShare} />
        </div>
      )}
      {next.length > 0 && (
        <ol className="fp-next-trips" aria-label={t.nextOf(plate)}>
          {next.map((step, index) => (
            <li key={step.trip.id}>
              <div className="fp-next-trips__path">
                <b>{pathLabel(step.trip)}</b>
                <small>{customerLabel(step, t)}</small>
              </div>
              <div className="fp-actions">
                {index === 0 && !now && (
                  <Button type="button" onClick={() => onAction(step, "start")}>{t.startTrip}</Button>
                )}
                <TripMenu step={step} onAction={onAction} onShare={onShare} />
              </div>
            </li>
          ))}
        </ol>
      )}
      <Button type="button" variant="secondary" onClick={onAdd}>
        {t.addTrip}
      </Button>
    </OpenCard>
  );
}
