import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import type { Trip } from "../../model/trips";
import { arriveTrip, fetchTrips, startTrip } from "../../services/tripService";
import { ShareDialog } from "../map/ShareDialog";
import { pathLabel } from "../routes/routeDraft";
import { placeLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { TRIP_TEXTS } from "./texts";
import { TripForm } from "./TripForm";
import { driverStep, errorMessage, farWarning, tripFor } from "./tripCard";

export interface DriverTripCardProps {
  accessToken: string;
  vehicleId: string;
  plate: string;
  /** Live [lat, lon] of the vehicle from the vehicle list. */
  position: [number, number] | null;
  canShareLinks?: boolean;
  /** The account admin lets this driver add trips (FTW-334). */
  canAddTrips?: boolean;
}

// View: the trip card of the driver "My vehicle" screen (FTW-200). Reads the trip again every 15 s.
export function DriverTripCard({ accessToken, vehicleId, plate, position, canShareLinks = false, canAddTrips = false }: DriverTripCardProps) {
  const [language] = useLanguage();
  const t = TRIP_TEXTS[language];
  const shared = SHARED_TEXTS[language];
  const queryClient = useQueryClient();
  const [confirming, setConfirming] = useState<string | null>(null);
  const [sharing, setSharing] = useState(false);
  const [adding, setAdding] = useState(false);
  const trips = useQuery({
    queryKey: ["trips", "driver", vehicleId],
    queryFn: () => fetchTrips(accessToken),
    enabled: accessToken !== "",
    refetchInterval: 15_000,
  });
  const action = useMutation({
    mutationFn: ({ kind, trip, routeId }: { kind: "start" | "arrive"; trip: Trip; routeId: string }) =>
      kind === "start" ? startTrip(accessToken, trip.id) : arriveTrip(accessToken, trip.id, routeId),
    onSuccess: (updated) => {
      queryClient.setQueryData<Trip[]>(["trips", "driver", vehicleId], (current) =>
        current?.map((trip) => (trip.id === updated.id ? updated : trip)),
      );
      void queryClient.invalidateQueries({ queryKey: ["trips"], refetchType: "inactive" });
      setConfirming(null);
    },
    onError: () => void trips.refetch(),
  });

  const trip = tripFor(trips.data ?? [], vehicleId);
  const step = trip && driverStep(trip);
  const farText = step ? farWarning(step.route, position, language) : null;
  const busy = action.isPending;
  const confirmationId = step && `${step.route.id}-${step.action}`;
  const showConfirmation = confirming === confirmationId;

  let info;
  if (trips.isPending) info = <p>{t.loadingTrip}</p>;
  else if (trips.isError) info = <p role="alert">{t.tripNotLoaded}</p>;
  else if (!step) info = <p>{t.noTrip}</p>;
  else
    info = (
      <p>
        <strong>{step.route.customerName ?? t.withoutCustomer}</strong>
        <small>
          <span>{placeLabel(step.route.origin)}</span> → <span>{placeLabel(step.route.destination)}</span>
        </small>
        {step.action === "start" && trip?.status === "ACTIVE" && (
          <small>{t.youLeave(placeLabel(step.route.origin))}</small>
        )}
        {step.after[0] && (
          <small>
            {t.next}: {pathLabel(step.after[0])}
            {step.after.length > 1 && t.more(step.after.length - 1)}
          </small>
        )}
      </p>
    );

  return (
    <>
      <section className="fp-mycard__trip fp-driver-trip" aria-label={t.trip}>
        <div className="fp-driver-trip__row">
          <span className="fp-icon" style={{ maskImage: `url("${routeIcon}")` }} aria-hidden="true" />
          {info}
          {step && confirmationId && !showConfirmation && (
            <Button type="button" disabled={busy} onClick={() => setConfirming(confirmationId)}>
              {step.action === "arrive" ? t.haveArrived : t.startTrip}
            </Button>
          )}
          {canAddTrips && (
            <Button type="button" variant="secondary" onClick={() => setAdding(true)}>
              {t.addTripShort}
            </Button>
          )}
          {canShareLinks && (
            <Button type="button" variant="secondary" onClick={() => setSharing(true)}>
              {shared.share}
            </Button>
          )}
        </div>
        {/* The focus brings the question into view on a small phone. */}
        {showConfirmation && step && trip && (
          <div className="fp-driver-trip__confirm">
            {farText && <p>{farText}</p>}
            <p>
              {step.action === "start" ? t.startTo(placeLabel(step.route.destination)) : t.markThis}
            </p>
            <Button type="button" autoFocus disabled={busy} onClick={() => action.mutate({ kind: step.action, trip, routeId: step.route.id })}>
              {t.confirm}
            </Button>
            <Button type="button" variant="secondary" disabled={busy} onClick={() => setConfirming(null)}>
              {shared.cancel}
            </Button>
          </div>
        )}
        {action.isError && (
          <div role="alert" className="fp-panel__error fp-driver-trip__error">
            {errorMessage(action.error, language)}
          </div>
        )}
      </section>
      {/* Outside the card, as in VehicleDetailPanel. */}
      {sharing && (
        <ShareDialog vehicleId={vehicleId} plate={plate} accessToken={accessToken} onClose={() => setSharing(false)} />
      )}
      {adding && <TripForm accessToken={accessToken} start={{ title: t.newTrip, vehicleId }} byDriver onClose={() => setAdding(false)} />}
    </>
  );
}
