import type { ReactNode } from "react";
import type { RouteWay } from "../../model/trips";
import { duration } from "../map/lastWeek";
import { RoutePath } from "../routes/RoutePath";
import { timeLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { OpenCard } from "../shared/OpenCard";
import { TRIP_TEXTS } from "./texts";
import { customerLabel } from "./VehicleTripsCard";
import type { TripStep } from "./vehicleTrips";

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
  const [language] = useLanguage();
  const t = TRIP_TEXTS[language];
  const { list, trip } = step;
  const facts = [
    trip.distanceKm != null && `${trip.distanceKm.toFixed(0)} km`,
    trip.movingMinutes != null && t.moving(duration(trip.movingMinutes)),
    trip.stoppedMinutes != null && t.stopped(duration(trip.stoppedMinutes)),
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
          <b><RoutePath route={trip} /></b>
          <span>{customerLabel(step, t)}</span>
          <small>
            {t.states[trip.status]} · {timeLabel(trip.arrivedAt ?? trip.startedAt ?? list.createdAt, language)}
          </small>
          {facts.length > 0 && <small>{facts.join(" · ")}</small>}
          {way && <small className={way.name ? undefined : "fp-way__new"}>{way.name ? t.tookWay(way.name) : t.tookAnother}</small>}
          {trip.arrivedFar && <small className="fp-map-card__warning">{t.arrivedFar}</small>}
        </>
      }
    >
      {children}
    </OpenCard>
  );
}
