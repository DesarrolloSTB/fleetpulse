import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import type { Trip } from "../../model/trips";
import { arriveTrip, fetchTrips, startTrip } from "../../services/tripService";
import { placeLabel } from "../shared/format";
import { errorMessage, farWarning, tripFor } from "./tripCard";

const NO_TRIP = "No trip planned.";

export interface DriverTripCardProps {
  accessToken: string;
  vehicleId: string;
  /** Live [lat, lon] of the vehicle from the vehicle list. */
  position: [number, number] | null;
  canShareLinks?: boolean;
}

// View: the trip card of the driver "My vehicle" screen (FTW-200). Reads the trip again every 15 s.
export function DriverTripCard({ accessToken, vehicleId, position, canShareLinks = false }: DriverTripCardProps) {
  const queryClient = useQueryClient();
  const [confirming, setConfirming] = useState<"start" | "arrive" | null>(null);
  const trips = useQuery({
    queryKey: ["trips", "driver", vehicleId],
    queryFn: () => fetchTrips(accessToken),
    enabled: accessToken !== "",
    refetchInterval: 15_000,
  });
  const action = useMutation({
    mutationFn: ({ kind, trip }: { kind: "start" | "arrive"; trip: Trip }) =>
      kind === "start" ? startTrip(accessToken, trip.id) : arriveTrip(accessToken, trip.id),
    onSuccess: (updated) => {
      queryClient.setQueryData<Trip[]>(["trips", "driver", vehicleId], (current) =>
        current?.map((trip) => (trip.id === updated.id ? updated : trip)),
      );
      void queryClient.invalidateQueries({ queryKey: ["trips"], refetchType: "inactive" });
      setConfirming(null);
    },
  });

  const trip = tripFor(trips.data ?? [], vehicleId);
  const farText = trip ? farWarning(trip, position) : null;
  const busy = action.isPending;
  const confirmingStart = trip?.status === "PLANNED" && confirming === "start";
  const confirmingArrive = trip?.status === "ACTIVE" && confirming === "arrive";

  let info;
  if (trips.isPending) info = <p>Loading trip…</p>;
  else if (trips.isError) info = <p role="alert">Could not load the trip.</p>;
  else if (!trip) info = <p>{NO_TRIP}</p>;
  else
    info = (
      <p>
        <strong>{trip.customerName}</strong>
        <small>
          <span>{placeLabel(trip.origin)}</span> → <span>{placeLabel(trip.destination)}</span>
        </small>
      </p>
    );

  return (
    <section className="fp-mycard__trip fp-driver-trip" aria-label="Trip">
      <div className="fp-driver-trip__row">
        <span className="fp-icon" style={{ maskImage: `url("${routeIcon}")` }} aria-hidden="true" />
        {info}
        {trip?.status === "PLANNED" && !confirmingStart && (
          <Button type="button" disabled={busy} onClick={() => setConfirming("start")}>
            Start trip
          </Button>
        )}
        {trip?.status === "ACTIVE" && !confirmingArrive && (
          <Button type="button" disabled={busy} onClick={() => setConfirming("arrive")}>
            I have arrived
          </Button>
        )}
        {canShareLinks && (
          <Button type="button" variant="secondary" disabled title="Coming soon">
            Share
          </Button>
        )}
      </div>
      {/* The focus brings the question into view on a small phone. */}
      {confirmingStart && trip && (
        <div className="fp-driver-trip__confirm">
          <p>Start the trip to {placeLabel(trip.destination)}?</p>
          <Button type="button" autoFocus disabled={busy} onClick={() => action.mutate({ kind: "start", trip })}>
            Confirm
          </Button>
          <Button type="button" variant="secondary" disabled={busy} onClick={() => setConfirming(null)}>
            Cancel
          </Button>
        </div>
      )}
      {confirmingArrive && trip && (
        <div className="fp-driver-trip__confirm">
          {farText && <p>{farText}</p>}
          <p>Mark this trip as arrived?</p>
          <Button type="button" autoFocus disabled={busy} onClick={() => action.mutate({ kind: "arrive", trip })}>
            Confirm
          </Button>
          <Button type="button" variant="secondary" disabled={busy} onClick={() => setConfirming(null)}>
            Cancel
          </Button>
        </div>
      )}
      {action.isError && (
        <div role="alert" className="fp-panel__error fp-driver-trip__error">
          {errorMessage(action.error)}
        </div>
      )}
    </section>
  );
}
