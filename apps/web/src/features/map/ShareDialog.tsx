import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, liquidGlass } from "@fleetpulse/ui";
import { QRCodeSVG } from "qrcode.react";
import type { ShareLink } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { createShareLink, fetchShareLinks, revokeShareLink } from "../../services/shareLinkService";

export interface ShareDialogProps {
  vehicleId: string;
  plate: string;
  accessToken: string;
  onClose: () => void;
}

type Expiry = "1h" | "24h" | "custom";

const EXPIRIES: readonly { id: Expiry; label: string }[] = [
  { id: "1h", label: "1 hour" },
  { id: "24h", label: "24 hours" },
  { id: "custom", label: "Pick a date" },
];

/** The ISO date the API expects; null when the custom date is not a valid date. */
function expiresAtFor(expiry: Expiry, custom: string): string | null {
  if (expiry === "1h") return new Date(Date.now() + 60 * 60 * 1000).toISOString();
  if (expiry === "24h") return new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString();
  const date = new Date(custom);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

function errorMessage(error: unknown): string {
  const code = error instanceof ApiError ? error.code : undefined;
  switch (code) {
    case "SHARE_LINKS_NOT_ALLOWED":
      return "Your account cannot share links for this vehicle.";
    case "ACCOUNT_READ_ONLY":
      return "Your account is read-only until the payment is made.";
    default:
      return "Could not update the share links. Try again.";
  }
}

// View: Figma "Web · Vehicle detail – Share" (FTW-181). Create a link with expiry, show it with
// QR and copy, and revoke the active links of the vehicle.
export function ShareDialog({ vehicleId, plate, accessToken, onClose }: ShareDialogProps) {
  const queryClient = useQueryClient();
  const [expiry, setExpiry] = useState<Expiry>("1h");
  const [custom, setCustom] = useState("");
  const [latest, setLatest] = useState<ShareLink | null>(null);
  const [copied, setCopied] = useState(false);

  const links = useQuery({
    queryKey: ["share-links", vehicleId],
    queryFn: () => fetchShareLinks(accessToken, vehicleId),
  });

  const create = useMutation({
    mutationFn: (expiresAt: string) => createShareLink(accessToken, vehicleId, { expiresAt }),
    onSuccess: (link) => {
      setLatest(link);
      setCopied(false);
      void queryClient.invalidateQueries({ queryKey: ["share-links", vehicleId] });
    },
  });

  const revoke = useMutation({
    mutationFn: (linkId: string) => revokeShareLink(accessToken, vehicleId, linkId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["share-links", vehicleId] });
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const expiresAt = expiresAtFor(expiry, custom);
    // The button is disabled without a custom date; a datetime-local input is always valid.
    if (expiresAt !== null) create.mutate(expiresAt);
  }

  async function copy() {
    if (latest === null) return;
    await navigator.clipboard.writeText(latest.url);
    setCopied(true);
  }

  const busy = create.isPending || revoke.isPending;
  const error = create.error ?? revoke.error ?? (links.isError ? links.error : null);

  return (
    <section className="fp-panel fp-share fp-glass" ref={liquidGlass} role="dialog" aria-label={`Share ${plate}`}>
      <h2 className="fp-panel__title">Share {plate}</h2>
      <form className="fp-share__form" aria-label="New share link" onSubmit={submit}>
        <fieldset className="fp-share__expiry">
          <legend>Link expiry</legend>
          {EXPIRIES.map(({ id, label }) => (
            <label key={id}>
              <input
                type="radio"
                name="expiry"
                value={id}
                checked={expiry === id}
                onChange={() => setExpiry(id)}
              />
              {label}
            </label>
          ))}
          {expiry === "custom" && (
            <input
              type="datetime-local"
              aria-label="Expiry date"
              value={custom}
              onChange={(event) => setCustom(event.target.value)}
            />
          )}
        </fieldset>
        <Button type="submit" disabled={busy || (expiry === "custom" && custom === "")}>
          Create link
        </Button>
      </form>
      {error !== null && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(error)}
        </p>
      )}
      {latest !== null && (
        <div className="fp-share__latest">
          <p className="fp-share__url">{latest.url}</p>
          <QRCodeSVG value={latest.url} size={168} marginSize={3} aria-label={`QR code of the link to ${plate}`} />
          <Button type="button" variant="secondary" onClick={() => void copy()}>
            {copied ? "Copied" : "Copy"}
          </Button>
        </div>
      )}
      <h3 className="fp-share__heading">Active links</h3>
      {links.data === undefined ? (
        <p role="status">{links.isLoading ? "Loading links…" : "Links unavailable."}</p>
      ) : links.data.length === 0 ? (
        <p>No active links.</p>
      ) : (
        <ul className="fp-share__links">
          {links.data.map((link) => (
            <li key={link.id}>
              <span className="fp-share__url">{link.url}</span>
              <small>Expires {new Date(link.expiresAt).toLocaleString()}</small>
              <Button type="button" variant="secondary" disabled={busy} onClick={() => revoke.mutate(link.id)}>
                Revoke
              </Button>
            </li>
          ))}
        </ul>
      )}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" onClick={onClose}>
          Close
        </Button>
      </div>
    </section>
  );
}