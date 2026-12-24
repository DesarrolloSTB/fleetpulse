import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button, liquidGlass } from "@fleetpulse/ui";
import { QRCodeSVG } from "qrcode.react";
import type { Trip } from "../../model/trips";
import { fetchTripShareLink } from "../../services/tripService";

export interface TripSharePanelProps {
  accessToken: string;
  trip: Trip;
  onClose: () => void;
}

// View: the customer link of GET /v1/trips/{id}/share, drawn with the same QR as ShareDialog.
// ShareDialog itself is for vehicle links (create/revoke with expiry), so it cannot be reused here.
export function TripSharePanel({ accessToken, trip, onClose }: TripSharePanelProps) {
  const [copied, setCopied] = useState(false);
  const link = useQuery({
    queryKey: ["trip-share", trip.id],
    queryFn: () => fetchTripShareLink(accessToken, trip.id),
  });
  const url = link.data?.url;

  async function copy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  return (
    <section className="fp-panel fp-share fp-glass" ref={liquidGlass} role="dialog" aria-label={`Share trip ${trip.vehiclePlate}`}>
      <h2 className="fp-panel__title">Share trip</h2>
      {link.isPending && <p role="status">Loading link…</p>}
      {link.isError && !url && (
        <>
          <p className="fp-panel__error" role="alert">
            Could not load the trip link. Try again.
          </p>
          <Button type="button" onClick={() => void link.refetch()}>
            Retry
          </Button>
        </>
      )}
      {url && (
        <div className="fp-share__latest">
          <p className="fp-share__url">{url}</p>
          <QRCodeSVG value={url} size={168} marginSize={3} role="img" aria-label={`QR code of the link to ${trip.vehiclePlate}`} />
          <Button type="button" variant="secondary" onClick={() => void copy(url)}>
            {copied ? "Copied" : "Copy"}
          </Button>
        </div>
      )}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" onClick={onClose}>
          Close
        </Button>
      </div>
    </section>
  );
}
