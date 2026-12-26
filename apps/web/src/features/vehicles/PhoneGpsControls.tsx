import { Button } from "@fleetpulse/ui";
import { useState } from "react";
import { usePhoneGps } from "./usePhoneGps";

interface Props {
  vehicleId: string;
  plate: string;
  /** The vehicle also has a GPS: the phone is only its backup (FTW-289). */
  hasGps: boolean;
}

export function PhoneGpsControls({ vehicleId, plate, hasGps }: Props) {
  const gps = usePhoneGps();
  const [confirmation, setConfirmation] = useState<"link" | "unlink" | null>(null);
  if (!gps.available) return null;

  const { status, busy, error } = gps;
  const linkedHere = status?.linked && status.plate === plate;
  const collecting = linkedHere && status.state === "collecting";
  const action = linkedHere ? "unlink" : "link";
  const linkText = hasGps
    ? `The GPS of ${plate} stays. This phone gives the location only when that GPS has no signal.`
    : `This phone will be the GPS of ${plate}.`;

  function confirm() {
    setConfirmation(null);
    if (action === "link") void gps.link(vehicleId, plate);
    else void gps.unlink();
  }

  return (
    <div role="group" aria-label="Phone GPS" className="fp-phone-gps">
      {status?.linked && !linkedHere && <p>This phone is linked to {status.plate}</p>}
      {collecting && <p>Tracking {plate} on this phone</p>}
      {linkedHere && status.needsAutostart && (
        <>
          <p>This phone closes apps to save battery. Open the setting and turn on FleetPulse to keep tracking.</p>
          <Button type="button" variant="secondary" disabled={busy} onClick={gps.openAutostart}>Open the setting</Button>
        </>
      )}
      {error && <p role="alert">{error.replace(/^[A-Z_]+:\s*/, "")}</p>}
      {status && (confirmation === action ? (
        <>
          <p>{linkedHere ? `Unlink this phone from ${plate}?` : linkText}</p>
          <Button type="button" disabled={busy} onClick={confirm}>Confirm</Button>
          <Button type="button" variant="secondary" disabled={busy} onClick={() => setConfirmation(null)}>Cancel</Button>
        </>
      ) : (
        <>
          {linkedHere && (
            <Button type="button" disabled={busy} onClick={collecting ? gps.stop : gps.start}>
              {collecting ? "Stop" : "Start"}
            </Button>
          )}
          <Button type="button" variant={linkedHere ? "secondary" : "primary"} disabled={busy} onClick={() => setConfirmation(action)}>
            {linkedHere ? "Unlink this phone" : "Use this phone as GPS"}
          </Button>
        </>
      ))}
    </div>
  );
}
