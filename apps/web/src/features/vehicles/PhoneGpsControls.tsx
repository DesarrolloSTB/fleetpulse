import { Button } from "@fleetpulse/ui";
import { useState } from "react";
import { usePhoneGps } from "./usePhoneGps";

interface Props {
  vehicleId: string;
  plate: string;
}

export function PhoneGpsControls({ vehicleId, plate }: Props) {
  const gps = usePhoneGps();
  const [confirmation, setConfirmation] = useState<"link" | "unlink" | null>(null);
  if (!gps.available) return null;

  const { status, busy, error } = gps;
  const linkedHere = status?.linked && status.plate === plate;
  const collecting = linkedHere && status.state === "collecting";
  const action = linkedHere ? "unlink" : "link";

  function confirm() {
    setConfirmation(null);
    if (action === "link") void gps.link(vehicleId, plate);
    else void gps.unlink();
  }

  return (
    <div role="group" aria-label="Phone GPS">
      {status?.linked && !linkedHere && <p>This phone is linked to {status.plate}</p>}
      {collecting && <p>Tracking {plate} on this phone</p>}
      {linkedHere && status.needsAutostart && (
        <p>To keep tracking, turn on Autostart for FleetPulse in the settings of this phone.</p>
      )}
      {error && <p role="alert">{error.replace(/^[A-Z_]+:\s*/, "")}</p>}
      {status && (confirmation === action ? (
        <>
          <p>{linkedHere ? `Unlink this phone from ${plate}?` : `This phone will replace the current GPS device for ${plate}.`}</p>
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
