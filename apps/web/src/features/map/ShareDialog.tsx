import { useState } from "react";
import { Button, GlassPicker, Loader } from "@fleetpulse/ui";
import { Dialog } from "../shared/Dialog";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { TripLink } from "../trips/TripSharePanel";
import { useOpenTrips } from "../trips/useTrips";
import type { Sharing } from "../users/permissions";
import { DIALOG_TEXTS } from "./dialogTexts";
import { VehicleLinks } from "./VehicleLinks";

export interface ShareDialogProps {
  vehicleId: string;
  plate: string;
  canShare: Sharing;
  accessToken: string;
  onClose: () => void;
}

// View: the two links that a vehicle can have, if the user can send both. The one of its trip is for the customer, and goes
// first (FTW-341, FTW-345).
export function ShareDialog({ vehicleId, plate, canShare, accessToken, onClose }: ShareDialogProps) {
  const t = useTexts(DIALOG_TEXTS);
  const { close } = useTexts(SHARED_TEXTS);
  const [what, setWhat] = useState<keyof Sharing>("customer");
  // Without an answer (the Personal plan has no trips) the window is the one of the private link.
  const trips = useOpenTrips(accessToken);
  const open = trips.data?.find((vehicle) => vehicle.vehicleId === vehicleId);
  const now = open?.now;
  const step = canShare.customer && now?.trip.customerId ? now : undefined;
  const personal = canShare.personal && (!step || what === "personal");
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
      {step && canShare.personal && (
        <GlassPicker
          label={t.whatToShare}
          options={[
            { value: "customer", label: t.customer },
            { value: "personal", label: t.personal },
          ]}
          value={what}
          onChange={setWhat}
        />
      )}
      {personal ? (
        <VehicleLinks vehicleId={vehicleId} plate={plate} hasTrip={now !== undefined || Boolean(open?.next.length)} accessToken={accessToken} />
      ) : step ? (
        <TripLink accessToken={accessToken} step={step} />
      ) : trips.isLoading ? (
        <Loader label={t.loadingLinks} />
      ) : (
        <p className="fp-share__note">{t.noCustomerTrip}</p>
      )}
    </Dialog>
  );
}
