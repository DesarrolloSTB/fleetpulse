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

// View: the link of the customer of one trip. It ends one day after the arrival, so there is no expiry to pick.
export function TripSharePanel({ accessToken, step: { list, trip }, onClose }: TripSharePanelProps) {
  const links = useQuery({
    queryKey: ["trip-share", list.id],
    queryFn: () => fetchTripShareLinks(accessToken, list.id),
  });
  return (
    <Dialog
      title={`Share trip ${list.vehiclePlate}`}
      onClose={onClose}
      actions={
        <Button type="button" variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      {links.isPending && <Loader label="Loading link…" />}
      {links.isLoadingError && <ErrorState message="Could not load the trip link." onRetry={() => void links.refetch()} />}
      {links.data?.filter(({ customerId }) => customerId === trip.customerId).map(({ id, url, customerName }) => (
        <LinkQr key={id} url={url} to={customerName ?? "the trip"} caption={customerName ?? "Trip link"} />
      ))}
    </Dialog>
  );
}
