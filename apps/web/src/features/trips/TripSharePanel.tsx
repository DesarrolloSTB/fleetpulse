import { useQuery } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import { fetchTripShareLinks } from "../../services/tripService";
import { Dialog } from "../shared/Dialog";
import { LinkQr } from "../shared/LinkQr";
import { ErrorState } from "../shared/ListStates";
import type { TripStep } from "./vehicleTrips";

export interface TripSharePanelProps {
  accessToken: string;
  step: TripStep;
  onClose: () => void;
}

/** The link of the customer of one trip. It ends one day after the arrival, so there is no expiry to pick. */
export function TripLink({ accessToken, step: { list, trip } }: Omit<TripSharePanelProps, "onClose">) {
  const links = useQuery({
    queryKey: ["trip-share", list.id],
    queryFn: () => fetchTripShareLinks(accessToken, list.id),
  });
  return (
    <>
      {links.isPending && <Loader label="Loading link…" />}
      {links.isLoadingError && <ErrorState message="Could not load the trip link." onRetry={() => void links.refetch()} />}
      {links.data?.filter(({ customerId }) => customerId === trip.customerId).map(({ id, url, customerName }) => (
        <LinkQr key={id} url={url} to={customerName ?? "the trip"} caption={customerName ?? "Trip link"} />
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
