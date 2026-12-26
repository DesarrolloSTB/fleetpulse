import { useState, type ReactNode } from "react";
import type { Trip, TripStatus } from "../../model/trips";
import { timeAgo, timeLabel } from "../shared/format";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { StopLine, VehicleBadge } from "./StopLine";
import { tripStops, tripSummary } from "./tripStops";

export const STATUS_LABELS: Record<TripStatus, string> = {
  ACTIVE: "In progress",
  PLANNED: "Planned",
  ARRIVED: "Done",
  ENDED: "Done",
};

/** With more stops, their names do not fit in one line: a computer shows them like a phone. */
const LINE_STOPS = 7;

function lastTime({ createdAt, startedAt, arrivedAt, endedAt }: Trip): [event: string, time: string] {
  if (endedAt) return ["Ended", endedAt];
  if (arrivedAt) return ["Arrived", arrivedAt];
  return startedAt ? ["Started", startedAt] : ["Created", createdAt];
}

export interface TripItemProps {
  trip: Trip;
  /** Its live row: where it is and its silhouette. */
  vehicle?: VehicleRow;
  children: ReactNode;
}

// View: one trip (FTW-249). First where the vehicle goes now, then its stops, then the actions.
export function TripItem({ trip, vehicle, children }: TripItemProps) {
  const [open, setOpen] = useState(false);
  const position = vehicle?.position ?? null;
  const stops = tripStops(trip, position);
  const summary = tripSummary(trip, stops, position);
  const [event, time] = lastTime(trip);
  const type = vehicle?.type ?? "TRUCK";
  return (
    <article className={`fp-trip${stops.length > LINE_STOPS ? " fp-trip--long" : ""}`} aria-label={`Trip of ${trip.vehiclePlate}`}>
      <header className="fp-trip__head">
        <h2>{trip.vehiclePlate}</h2>
        <span className={`fp-tag fp-tag--${trip.status.toLowerCase()}`}>{STATUS_LABELS[trip.status]}</span>
        <small title={timeLabel(time)}>
          {event} {timeAgo(time)}
        </small>
      </header>
      <div className="fp-trip__now">
        {stops.some((stop) => stop.vehicle) && <VehicleBadge type={type} />}
        <p>
          <small>{summary.label}</small>
          {summary.place && <strong>{summary.place}</strong>}
          {summary.customer && <small className="fp-trip__customer">{summary.customer}</small>}
          {summary.detail && <small>{summary.detail}</small>}
        </p>
        {trip.routes.length > 1 && <small className="fp-trip__count">{summary.count}</small>}
      </div>
      <div className="fp-trip__line" data-open={open}>
        <div className="fp-trip__bar" aria-hidden="true">
          {stops.slice(1).map((stop) => (
            <span key={stop.id} className={`fp-stop__way${stop.free ? " fp-stop__way--free" : ""}`} data-state={stop.state} />
          ))}
        </div>
        <StopLine stops={stops} vehicleType={type} />
      </div>
      <div className="fp-actions">
        {stops.length > 2 && (
          <button type="button" className="fp-trip__toggle" aria-expanded={open} onClick={() => setOpen(!open)}>
            {open ? "Hide the stops" : `See the ${stops.length} stops`}
          </button>
        )}
        {children}
      </div>
    </article>
  );
}
