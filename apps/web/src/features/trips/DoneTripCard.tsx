import type { ReactNode } from "react";
import type { RouteWay } from "../../model/trips";
import { duration } from "../map/lastWeek";
import { pathLabel } from "../routes/routeDraft";
import { timeLabel } from "../shared/format";
import { OpenCard } from "../shared/OpenCard";
import { customerLabel } from "./VehicleTripsCard";
import { TRIP_STATES, type TripStep } from "./vehicleTrips";

export interface DoneTripCardProps {
  step: TripStep;
  color: string;
  open: boolean;
  onToggle: () => void;
  /** The road that it drove, when it was not the known one. Without a name it waits for an answer. */
  way?: RouteWay;
  /** Its buttons, only in the open card. */
  children: ReactNode;
}

// View: one trip that ended, with what really happened (FTW-308, FTW-330).
export function DoneTripCard({ step, color, open, onToggle, way, children }: DoneTripCardProps) {
  const { list, trip } = step;
  const facts = [
    trip.distanceKm != null && `${trip.distanceKm.toFixed(0)} km`,
    trip.movingMinutes != null && `${duration(trip.movingMinutes)} moving`,
    trip.stoppedMinutes != null && `${duration(trip.stoppedMinutes)} stopped`,
    trip.driverName,
  ].filter(Boolean);
  return (
    <OpenCard
      open={open}
      onToggle={onToggle}
      color={color}
      title={list.vehiclePlate}
      summary={
        <>
          <b>{pathLabel(trip)}</b>
          <span>{customerLabel(step)}</span>
          <small>
            {TRIP_STATES[trip.status]} · {timeLabel(trip.arrivedAt ?? trip.startedAt ?? list.createdAt)}
          </small>
          {facts.length > 0 && <small>{facts.join(" · ")}</small>}
          {way && <small className={way.name ? undefined : "fp-way__new"}>{way.name ? `It took: ${way.name}` : "It took another way"}</small>}
          {trip.arrivedFar && <small className="fp-map-card__warning">It arrived far from the destination</small>}
        </>
      }
    >
      {children}
    </OpenCard>
  );
}
