import { Button } from "@fleetpulse/ui";
import { useState } from "react";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { VEHICLE_TEXTS } from "./texts";
import { useLinkedPhone } from "./useLinkedPhone";
import { usePhoneGps } from "./usePhoneGps";

interface Props {
  vehicleId: string;
  plate: string;
  /** The vehicle also has a GPS: the phone is only its backup (FTW-289). */
  hasGps: boolean;
}

// The bottom bar of the phone must not cover the question and its buttons.
const center = (element: HTMLElement | null) => element?.scrollIntoView?.({ block: "center" });

export function PhoneGpsControls({ vehicleId, plate, hasGps }: Props) {
  const t = useTexts(VEHICLE_TEXTS);
  const { cancel } = useTexts(SHARED_TEXTS);
  const gps = usePhoneGps();
  const [confirmation, setConfirmation] = useState<"link" | "unlink" | null>(null);
  const { owner, asking } = useLinkedPhone(vehicleId, confirmation === "link");
  if (!gps.available) return null;

  const { status, busy, error } = gps;
  const linkedHere = status?.linked && status.plate === plate;
  const collecting = linkedHere && status.state === "collecting";
  const action = linkedHere ? "unlink" : "link";
  const linkText = hasGps ? t.linkBackup(plate) : t.linkOnly(plate);

  function confirm() {
    setConfirmation(null);
    if (action === "link") void gps.link(vehicleId, plate);
    else void gps.unlink();
  }

  return (
    <div role="group" aria-label={t.phoneGps} className="fp-phone-gps">
      {status?.linked && !linkedHere && <p>{t.linkedTo(status.plate ?? "")}</p>}
      {collecting && <p>{t.tracking(plate)}</p>}
      {linkedHere && status.needsAutostart && (
        <>
          <p>{t.autostart}</p>
          <Button type="button" variant="secondary" disabled={busy} onClick={gps.openAutostart}>{t.openSetting}</Button>
        </>
      )}
      {error && <p role="alert">{t.gpsErrors[error.split(":")[0]!] ?? t.gpsFailed}</p>}
      {status && (confirmation === action ? (
        <>
          <p ref={center}>{linkedHere ? t.unlinkQuestion(plate) : linkText}</p>
          {!linkedHere && owner && <p role="alert" ref={center}>{t.otherPhone(owner, plate)}</p>}
          <Button type="button" disabled={busy || asking} onClick={confirm}>{t.confirm}</Button>
          <Button type="button" variant="secondary" disabled={busy} onClick={() => setConfirmation(null)}>{cancel}</Button>
        </>
      ) : (
        <>
          {linkedHere && (
            <Button type="button" disabled={busy} onClick={collecting ? gps.stop : gps.start}>
              {collecting ? t.stop : t.start}
            </Button>
          )}
          <Button type="button" variant={linkedHere ? "secondary" : "primary"} disabled={busy} onClick={() => setConfirmation(action)}>
            {linkedHere ? t.unlink : t.link}
          </Button>
        </>
      ))}
    </div>
  );
}
