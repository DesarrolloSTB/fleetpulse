import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, GlassPicker, Loader } from "@fleetpulse/ui";
import powerIcon from "../../assets/power.svg";
import type { ShareLink } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { createShareLink, fetchShareLinks, revokeShareLink } from "../../services/shareLinkService";
import { timeLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { LinkQr } from "../shared/LinkQr";
import { ErrorState } from "../shared/ListStates";
import { RowButton } from "../shared/RowButton";
import { DIALOG_TEXTS } from "./dialogTexts";
import type { ShareDialogProps } from "./ShareDialog";

type Texts = (typeof DIALOG_TEXTS)["en"];
type Expiry = keyof Texts["expiries"];

const EXPIRIES: readonly Expiry[] = ["1h", "24h", "custom"];
const HOUR = 60 * 60 * 1000;

/** The ISO date the API expects; null when the custom date is not a valid date. */
function expiresAtFor(expiry: Expiry, custom: string): string | null {
  if (expiry === "1h") return new Date(Date.now() + HOUR).toISOString();
  if (expiry === "24h") return new Date(Date.now() + 24 * HOUR).toISOString();
  // The picked date is in the time of Ecuador, like the "Ends" date of the link.
  const date = new Date(`${custom}-05:00`);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

function errorMessage(error: unknown, t: Texts, fallback = t.linksNotUpdated): string {
  const code = error instanceof ApiError ? error.code : undefined;
  if (code === "SHARE_LINKS_NOT_ALLOWED") return t.notAllowed;
  return code === "ACCOUNT_READ_ONLY" ? t.readOnly : fallback;
}

// View: create the link of a vehicle with its end, and see, send or remove the active ones (FTW-181, FTW-280).
export function VehicleLinks({ vehicleId, plate, accessToken }: Omit<ShareDialogProps, "canShare" | "onClose">) {
  const [language] = useLanguage();
  const t = DIALOG_TEXTS[language];
  const ends = (link: ShareLink) => t.ends(timeLabel(link.expiresAt, language));
  const queryClient = useQueryClient();
  const [expiry, setExpiry] = useState<Expiry>("1h");
  const [custom, setCustom] = useState("");
  const [chosen, setChosen] = useState<string>();

  const queryKey = ["share-links", vehicleId];
  const links = useQuery({
    queryKey,
    queryFn: () => fetchShareLinks(accessToken, vehicleId),
  });
  const shown = links.data?.find(({ id }) => id === chosen) ?? links.data?.[0];
  const others = links.data?.filter((link) => link !== shown) ?? [];
  const change = (next: (links: ShareLink[]) => ShareLink[]) =>
    queryClient.setQueryData<ShareLink[]>(queryKey, (before = []) => next(before));

  const create = useMutation({
    mutationFn: (expiresAt: string) => createShareLink(accessToken, vehicleId, { expiresAt }),
    onSuccess: (link) => {
      setChosen(link.id);
      change((before) => [link, ...before]);
    },
  });
  const remove = useMutation({
    mutationFn: (linkId: string) => revokeShareLink(accessToken, vehicleId, linkId),
    onSuccess: (_, linkId) => change((before) => before.filter(({ id }) => id !== linkId)),
  });

  function submit() {
    const expiresAt = expiresAtFor(expiry, custom);
    // The button is disabled without a custom date; a datetime-local input is always valid.
    if (expiresAt !== null) create.mutate(expiresAt);
  }

  // The list that is on its way would take out a new link.
  const busy = links.isPending || create.isPending || remove.isPending;
  const error = create.error ?? remove.error;
  return (
    <>
      <p className="fp-share__note">{t.vehicleLinkText}</p>
      <GlassPicker label={t.expiry} options={EXPIRIES.map((value) => ({ value, label: t.expiries[value] }))} value={expiry} onChange={setExpiry} />
      {expiry === "custom" && (
        <input type="datetime-local" aria-label={t.expiryDate} value={custom} onChange={(event) => setCustom(event.target.value)} />
      )}
      <Button type="button" variant={shown ? "secondary" : "primary"} disabled={busy || (expiry === "custom" && custom === "")} onClick={submit}>
        {t.createLink}
      </Button>
      {error !== null && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(error, t)}
        </p>
      )}
      {links.isPending && <Loader label={t.loadingLinks} />}
      {links.isLoadingError && <ErrorState message={errorMessage(links.error, t, t.linksNotLoaded)} onRetry={() => void links.refetch()} />}
      {shown && (
        <LinkQr key={shown.id} url={shown.url} to={plate} caption={ends(shown)} asked={shown.id === chosen}>
          <RowButton icon={powerIcon} label={t.removeLink} danger disabled={busy} onClick={() => remove.mutate(shown.id)} />
        </LinkQr>
      )}
      {others.length > 0 && (
        <>
          <h3 className="fp-share__heading">{t.otherLinks}</h3>
          <ul className="fp-share__links">
            {others.map((link) => (
              <li key={link.id}>
                {ends(link)}
                <Button type="button" variant="secondary" onClick={() => setChosen(link.id)}>
                  {t.seeQr}
                </Button>
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  );
}
