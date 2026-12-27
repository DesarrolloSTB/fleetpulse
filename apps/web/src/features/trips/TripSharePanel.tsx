import { useQuery } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import { fetchTripShareLinks } from "../../services/tripService";
import { Dialog } from "../shared/Dialog";
import { useTexts } from "../shared/language";
import { LinkQr } from "../shared/LinkQr";
import { ErrorState } from "../shared/ListStates";
import { TRIP_TEXTS } from "./texts";
import type { TripStep } from "./vehicleTrips";

export interface TripSharePanelProps {
  accessToken: string;
  step: TripStep;
  onClose: () => void;
}

/** The link of the customer of one trip. It ends one day after the arrival, so there is no expiry to pick. */
export function TripLink({ accessToken, step: { list, trip } }: Omit<TripSharePanelProps, "onClose">) {
  const t = useTexts(TRIP_TEXTS);
  const links = useQuery({
    queryKey: ["trip-share", list.id],
    queryFn: () => fetchTripShareLinks(accessToken, list.id),
  });
  return (
    <>
      {links.isPending && <Loader label={t.loadingLink} />}
      {links.isLoadingError && <ErrorState message={t.linkNotLoaded} onRetry={() => void links.refetch()} />}
      {links.data?.filter(({ customerId }) => customerId === trip.customerId).map(({ id, url, customerName }) => (
        <LinkQr key={id} url={url} to={customerName ?? t.theTrip} caption={customerName ?? t.tripLink} />
      ))}
    </>
  );
}

// View: the window with the link of one trip.
export function TripSharePanel({ accessToken, step, onClose }: TripSharePanelProps) {
  return (
    <Dialog
      title={`Share trip ${step.list.vehiclePlate}`}
      onClose={onClose}
      actions={
        <Button type="button" variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      <TripLink accessToken={accessToken} step={step} />
    </Dialog>
  );
}
