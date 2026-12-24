import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button, liquidGlass } from "@fleetpulse/ui";
import { QRCodeSVG } from "qrcode.react";
import type { ShareLink, Trip } from "../../model/trips";
import { fetchTripShareLinks } from "../../services/tripService";

export interface TripSharePanelProps {
  accessToken: string;
  trip: Trip;
  onClose: () => void;
}

// View: the links of GET /v1/trips/{id}/share, one per customer, drawn with the same QR as ShareDialog.
// ShareDialog itself is for vehicle links (create/revoke with expiry), so it cannot be reused here.
export function TripSharePanel({ accessToken, trip, onClose }: TripSharePanelProps) {
  const links = useQuery({
    queryKey: ["trip-share", trip.id],
    queryFn: () => fetchTripShareLinks(accessToken, trip.id),
  });
  return (
    <section className="fp-panel fp-share fp-glass" ref={liquidGlass} role="dialog" aria-label={`Share trip ${trip.vehiclePlate}`}>
      <h2 className="fp-panel__title">Share trip</h2>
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
      {links.data?.map((item) => <TripLink key={item.id} {...item} />)}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" onClick={onClose}>
          Close
        </Button>
      </div>
    </section>
  );
}

function TripLink({ url, customerName }: ShareLink) {
  const [copied, setCopied] = useState(false);
  async function copy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  return (
    <div className="fp-share__latest">
      <strong>{customerName}</strong>
      <p className="fp-share__url">{url}</p>
      <QRCodeSVG value={url} size={168} marginSize={3} role="img" aria-label={`QR code of the link to ${customerName}`} />
      <Button type="button" variant="secondary" onClick={() => void copy(url)}>
        {copied ? "Copied" : "Copy"}
      </Button>
    </div>
  );
}
