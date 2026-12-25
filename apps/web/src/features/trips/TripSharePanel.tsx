import { useQuery } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { Trip } from "../../model/trips";
import { fetchTripShareLinks } from "../../services/tripService";
import { Dialog } from "../shared/Dialog";
import { LinkQr } from "../shared/LinkQr";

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
      {links.isPending && <p role="status">Loading link…</p>}
      {links.isError && !links.data && (
        <>
          <p className="fp-panel__error" role="alert">
            Could not load the trip link. Try again.
          </p>
          <Button type="button" onClick={() => void links.refetch()}>
            Retry
          </Button>
        </>
      )}
      {links.data?.map(({ id, url, customerName }) => (
        <LinkQr key={id} url={url} to={customerName ?? "the trip"} caption={customerName ?? "Trip link"} />
      ))}
    </Dialog>
  );
}
