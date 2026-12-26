import type { ReactNode } from "react";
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
  /** Its buttons, only in the open card. */
  children: ReactNode;
}

// View: one trip that ended, with what really happened (FTW-308, FTW-330).
export function DoneTripCard({ step, color, open, onToggle, children }: DoneTripCardProps) {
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
          {trip.arrivedFar && <small className="fp-map-card__warning">It arrived far from the destination</small>}
        </>
      }
    >
      <div className="fp-actions">{children}</div>
    </OpenCard>
  );
}
