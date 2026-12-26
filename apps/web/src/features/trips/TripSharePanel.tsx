import { useQuery } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import type { Trip } from "../../model/trips";
import { fetchTripShareLinks } from "../../services/tripService";
import { Dialog } from "../shared/Dialog";
import { LinkQr } from "../shared/LinkQr";
import { ErrorState } from "../shared/ListStates";

export interface TripSharePanelProps {
  accessToken: string;
  trip: Trip;
  onClose: () => void;
}

// View: the links of GET /v1/trips/{id}/share, one per customer. They end with the trip, so there is no expiry to pick.
export function TripSharePanel({ accessToken, trip, onClose }: TripSharePanelProps) {
  const links = useQuery({
    queryKey: ["trip-share", trip.id],
    queryFn: () => fetchTripShareLinks(accessToken, trip.id),
  });
  return (
    <Dialog
      title={`Share trip ${trip.vehiclePlate}`}
      onClose={onClose}
      actions={
        <Button type="button" variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      {links.isPending && <Loader label="Loading link…" />}
      {links.isLoadingError && <ErrorState message="Could not load the trip link." onRetry={() => void links.refetch()} />}
      {links.data?.map(({ id, url, customerName }) => (
        <LinkQr key={id} url={url} to={customerName ?? "the trip"} caption={customerName ?? "Trip link"} />
      ))}
    </Dialog>
  );
}
