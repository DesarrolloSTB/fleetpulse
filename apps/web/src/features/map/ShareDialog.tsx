import { useState } from "react";
import { Button, GlassPicker } from "@fleetpulse/ui";
import { Dialog } from "../shared/Dialog";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { TripLink } from "../trips/TripSharePanel";
import { useOpenTrips } from "../trips/useTrips";
import { DIALOG_TEXTS } from "./dialogTexts";
import { VehicleLinks } from "./VehicleLinks";

export interface ShareDialogProps {
  vehicleId: string;
  plate: string;
  accessToken: string;
  onClose: () => void;
}

// View: the two links that a vehicle can have. The one of its trip is for the customer, and goes first (FTW-311, FTW-341).
export function ShareDialog({ vehicleId, plate, accessToken, onClose }: ShareDialogProps) {
  const t = useTexts(DIALOG_TEXTS);
  const { close } = useTexts(SHARED_TEXTS);
  const [what, setWhat] = useState<"trip" | "vehicle">("trip");
  // Without an answer (the Personal plan has no trips) the window is the one of the vehicle.
  const now = useOpenTrips(accessToken).data?.find((vehicle) => vehicle.vehicleId === vehicleId)?.now;
  const step = now?.trip.customerId ? now : undefined;
  return (
    <Dialog
      title={t.shareTitle(plate)}
      onClose={onClose}
      actions={
        <div className="fp-confirm">
          <Button type="button" variant="secondary" onClick={onClose}>
            {close}
          </Button>
        </div>
      }
    >
      {step && (
        <GlassPicker
          label={t.whatToShare}
          options={[
            { value: "trip", label: t.trip },
            { value: "vehicle", label: t.vehicle },
          ]}
          value={what}
          onChange={setWhat}
        />
      )}
      {step && what === "trip" ? (
        <TripLink accessToken={accessToken} step={step} />
      ) : (
        <VehicleLinks vehicleId={vehicleId} plate={plate} accessToken={accessToken} />
      )}
    </Dialog>
  );
}
