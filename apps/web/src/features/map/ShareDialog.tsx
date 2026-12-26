import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, GlassPicker, Loader } from "@fleetpulse/ui";
import shareIcon from "../../assets/share.svg";
import type { ShareLink } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { createShareLink, fetchShareLinks, revokeShareLink } from "../../services/shareLinkService";
import { Dialog } from "../shared/Dialog";
import { timeLabel } from "../shared/format";
import { CopyButton, LinkQr } from "../shared/LinkQr";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { TripLink } from "../trips/TripSharePanel";
import { useOpenTrips } from "../trips/useTrips";

export interface ShareDialogProps {
  vehicleId: string;
  plate: string;
  accessToken: string;
  onClose: () => void;
}

type Expiry = "1h" | "24h" | "custom";

const EXPIRIES: readonly { value: Expiry; label: string }[] = [
  { value: "1h", label: "1 hour" },
  { value: "24h", label: "24 hours" },
  { value: "custom", label: "Pick a date" },
];

/** The ISO date the API expects; null when the custom date is not a valid date. */
function expiresAtFor(expiry: Expiry, custom: string): string | null {
  if (expiry === "1h") return new Date(Date.now() + 60 * 60 * 1000).toISOString();
  if (expiry === "24h") return new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString();
  // The picked date is in the time of Ecuador, like the "Ends" date of the link.
  const date = new Date(`${custom}-05:00`);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

const ends = (link: ShareLink) => `Ends ${timeLabel(link.expiresAt)}`;

function errorMessage(error: unknown, fallback = "Could not update the share links. Try again."): string {
  const code = error instanceof ApiError ? error.code : undefined;
  switch (code) {
    case "SHARE_LINKS_NOT_ALLOWED":
      return "Your account cannot share links for this vehicle.";
    case "ACCOUNT_READ_ONLY":
      return "Your account is read-only until the payment is made.";
    default:
      return fallback;
  }
}

// View: create a link with its expiry, see its QR code, and copy, see or revoke the active links (FTW-181, FTW-280).
// With a customer on the way, the link of that trip goes first (FTW-311).
export function ShareDialog({ vehicleId, plate, accessToken, onClose }: ShareDialogProps) {
  const queryClient = useQueryClient();
  const [expiry, setExpiry] = useState<Expiry>("1h");
  const [custom, setCustom] = useState("");
  const [shown, setShown] = useState<ShareLink | null>(null);

  // Without an answer (the Personal plan has no trips) the window is the one of the vehicle.
  const trip = useOpenTrips(accessToken).data?.find((vehicle) => vehicle.vehicleId === vehicleId)?.now;

  const links = useQuery({
    queryKey: ["share-links", vehicleId],
    queryFn: () => fetchShareLinks(accessToken, vehicleId),
  });

  const create = useMutation({
    mutationFn: (expiresAt: string) => createShareLink(accessToken, vehicleId, { expiresAt }),
    onSuccess: (link) => {
      setShown(link);
      void queryClient.invalidateQueries({ queryKey: ["share-links", vehicleId] });
    },
  });

  const revoke = useMutation({
    mutationFn: (linkId: string) => revokeShareLink(accessToken, vehicleId, linkId),
    onSuccess: (_, linkId) => {
      // A revoked link does not open anymore.
      if (shown?.id === linkId) setShown(null);
      void queryClient.invalidateQueries({ queryKey: ["share-links", vehicleId] });
    },
  });

  function submit() {
    const expiresAt = expiresAtFor(expiry, custom);
    // The button is disabled without a custom date; a datetime-local input is always valid.
    if (expiresAt !== null) create.mutate(expiresAt);
  }

  const busy = create.isPending || revoke.isPending;
  const error = create.error ?? revoke.error ?? (links.isRefetchError ? links.error : null);

  return (
    <Dialog
      title={`Share ${plate}`}
      onClose={onClose}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Close
          </Button>
          <Button type="button" disabled={busy || (expiry === "custom" && custom === "")} onClick={submit}>
            Create link
          </Button>
        </>
      }
    >
      {trip?.trip.customerId && (
        <>
          <h3 className="fp-share__heading">Link for the customer of this trip</h3>
          <TripLink accessToken={accessToken} step={trip} />
        </>
      )}
      <h3 className="fp-share__heading">Link of the vehicle</h3>
      <p className="fp-share__note">Shows all the movement of the vehicle until it expires.</p>
      <GlassPicker label="Link expiry" options={EXPIRIES} value={expiry} onChange={setExpiry} />
      {expiry === "custom" && (
        <input
          type="datetime-local"
          aria-label="Expiry date"
          value={custom}
          onChange={(event) => setCustom(event.target.value)}
        />
      )}
      {error !== null && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(error)}
        </p>
      )}
      {shown !== null && <LinkQr key={shown.id} url={shown.url} to={plate} caption={ends(shown)} />}
      <h3 className="fp-share__heading">Active links</h3>
      <div className="fp-share__list">
        {links.data === undefined ? (
          links.isLoadingError ? (
            <ErrorState message={errorMessage(links.error, "Could not load the share links.")} onRetry={() => void links.refetch()} />
          ) : (
            <Loader label="Loading links…" />
          )
        ) : links.data.length === 0 ? (
          <EmptyState icon={shareIcon} title="No active links.">
            Choose when it ends and create one.
          </EmptyState>
        ) : (
          <ul className="fp-share__links">
            {links.data.map((link) => (
              <li key={link.id}>
                {ends(link)}
                <div className="fp-share__buttons">
                  <CopyButton url={link.url} />
                  <Button type="button" variant="secondary" onClick={() => setShown(link)}>
                    See QR
                  </Button>
                  <Button type="button" variant="secondary" disabled={busy} onClick={() => revoke.mutate(link.id)}>
                    Revoke
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </Dialog>
  );
}
