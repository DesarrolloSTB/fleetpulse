import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, GlassPicker, Loader } from "@fleetpulse/ui";
import shareIcon from "../../assets/share.svg";
import type { ShareLink } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { createShareLink, fetchShareLinks, revokeShareLink } from "../../services/shareLinkService";
import { Dialog } from "../shared/Dialog";
import { timeLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { CopyButton, LinkQr } from "../shared/LinkQr";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { SHARED_TEXTS } from "../shared/texts";
import { TripLink } from "../trips/TripSharePanel";
import { useOpenTrips } from "../trips/useTrips";
import { DIALOG_TEXTS } from "./dialogTexts";

export interface ShareDialogProps {
  vehicleId: string;
  plate: string;
  accessToken: string;
  onClose: () => void;
}

type Texts = (typeof DIALOG_TEXTS)["en"];
type Expiry = keyof Texts["expiries"];

const EXPIRIES: readonly Expiry[] = ["1h", "24h", "custom"];

/** The ISO date the API expects; null when the custom date is not a valid date. */
function expiresAtFor(expiry: Expiry, custom: string): string | null {
  if (expiry === "1h") return new Date(Date.now() + 60 * 60 * 1000).toISOString();
  if (expiry === "24h") return new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString();
  // The picked date is in the time of Ecuador, like the "Ends" date of the link.
  const date = new Date(`${custom}-05:00`);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

function errorMessage(error: unknown, t: Texts, fallback = t.linksNotUpdated): string {
  const code = error instanceof ApiError ? error.code : undefined;
  switch (code) {
    case "SHARE_LINKS_NOT_ALLOWED":
      return t.notAllowed;
    case "ACCOUNT_READ_ONLY":
      return t.readOnly;
    default:
      return fallback;
  }
}

// View: create a link with its expiry, see its QR code, and copy, see or revoke the active links (FTW-181, FTW-280).
// With a customer on the way, the link of that trip goes first (FTW-311).
export function ShareDialog({ vehicleId, plate, accessToken, onClose }: ShareDialogProps) {
  const [language] = useLanguage();
  const t = DIALOG_TEXTS[language];
  const ends = (link: ShareLink) => t.ends(timeLabel(link.expiresAt, language));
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
      title={t.shareTitle(plate)}
      onClose={onClose}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {SHARED_TEXTS[language].close}
          </Button>
          <Button type="button" disabled={busy || (expiry === "custom" && custom === "")} onClick={submit}>
            {t.createLink}
          </Button>
        </>
      }
    >
      {trip?.trip.customerId && (
        <>
          <h3 className="fp-share__heading">{t.customerLink}</h3>
          <TripLink accessToken={accessToken} step={trip} />
        </>
      )}
      <h3 className="fp-share__heading">{t.vehicleLink}</h3>
      <p className="fp-share__note">{t.vehicleLinkText}</p>
      <GlassPicker label={t.expiry} options={EXPIRIES.map((value) => ({ value, label: t.expiries[value] }))} value={expiry} onChange={setExpiry} />
      {expiry === "custom" && (
        <input
          type="datetime-local"
          aria-label={t.expiryDate}
          value={custom}
          onChange={(event) => setCustom(event.target.value)}
        />
      )}
      {error !== null && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(error, t)}
        </p>
      )}
      {shown !== null && <LinkQr key={shown.id} url={shown.url} to={plate} caption={ends(shown)} />}
      <h3 className="fp-share__heading">{t.activeLinks}</h3>
      <div className="fp-share__list">
        {links.data === undefined ? (
          links.isLoadingError ? (
            <ErrorState message={errorMessage(links.error, t, t.linksNotLoaded)} onRetry={() => void links.refetch()} />
          ) : (
            <Loader label={t.loadingLinks} />
          )
        ) : links.data.length === 0 ? (
          <EmptyState icon={shareIcon} title={t.noLinks}>
            {t.noLinksText}
          </EmptyState>
        ) : (
          <ul className="fp-share__links">
            {links.data.map((link) => (
              <li key={link.id}>
                {ends(link)}
                <div className="fp-share__buttons">
                  <CopyButton url={link.url} />
                  <Button type="button" variant="secondary" onClick={() => setShown(link)}>
                    {t.seeQr}
                  </Button>
                  <Button type="button" variant="secondary" disabled={busy} onClick={() => revoke.mutate(link.id)}>
                    {t.revoke}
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
