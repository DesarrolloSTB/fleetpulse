import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import shareIcon from "../../assets/share.svg";
import { ShareDialog } from "../map/ShareDialog";
import { RoutePath } from "../routes/RoutePath";
import { placeLabel } from "../shared/format";
import { useTexts } from "../shared/language";
import { RowButton } from "../shared/RowButton";
import { SHARED_TEXTS } from "../shared/texts";
import type { Sharing } from "../users/permissions";
import { ArriveSlide } from "./ArriveSlide";
import { TRIP_TEXTS } from "./texts";
import { TripQuestion } from "./TripQuestion";
import { useOpenTrips } from "./useTrips";
import { customerLabel } from "./VehicleTripsCard";
import "./driverTrip.css";

export interface DriverTripCardProps {
  accessToken: string;
  vehicleId: string;
  plate: string;
  /** Live [lat, lon] of the vehicle from the vehicle list. */
  position: [number, number] | null;
  canShare: Sharing;
}

// View: the trip of now, or else the next one, in "My vehicle" (FTW-200, FTW-348).
export function DriverTripCard({ accessToken, vehicleId, plate, position, canShare }: DriverTripCardProps) {
  const t = useTexts(TRIP_TEXTS);
  const shared = useTexts(SHARED_TEXTS);
  const [starting, setStarting] = useState(false);
  const [sharing, setSharing] = useState(false);
  const trips = useOpenTrips(accessToken, { enabled: accessToken !== "" });
  const { now, next = [], between } = trips.data?.find((vehicle) => vehicle.vehicleId === vehicleId) ?? {};
  const step = now ?? next[0];
  const after = now ? next : next.slice(1);

  let info;
  if (trips.isPending) info = t.loadingTrip;
  else if (!trips.data) info = <span role="alert">{t.tripNotLoaded}</span>;
  else if (!step) info = t.noTrip;
  else
    info = (
      <>
        <strong><RoutePath route={step.trip} /></strong>
        <small>{customerLabel(step, t)}</small>
        {between && <small>{t.youLeave(placeLabel(step.trip.origin))}</small>}
        {after[0] && (
          <small>
            {t.next}: <RoutePath route={after[0].trip} />
            {after.length > 1 && t.more(after.length - 1)}
          </small>
        )}
      </>
    );

  return (
    <>
      <section className="fp-driver-trip" aria-label={t.trip}>
        <ArriveSlide accessToken={accessToken} position={position} step={now} />
        <div className="fp-driver-trip__info">
          <span className="fp-icon" style={{ maskImage: `url("${routeIcon}")` }} aria-hidden="true" />
          <p>{info}</p>
        </div>
        {step && !now && (
          <Button type="button" onClick={() => setStarting(true)}>
            {t.startTrip}
          </Button>
        )}
        {(canShare.customer || canShare.personal) && <RowButton icon={shareIcon} label={shared.share} onClick={() => setSharing(true)} />}
      </section>
      {starting && step && (
        <TripQuestion accessToken={accessToken} question={{ step, action: "start" }} position={position} onClose={() => setStarting(false)} />
      )}
      {/* Outside the card, as in VehicleDetailPanel. */}
      {sharing && <ShareDialog vehicleId={vehicleId} plate={plate} canShare={canShare} accessToken={accessToken} onClose={() => setSharing(false)} />}
    </>
  );
}
