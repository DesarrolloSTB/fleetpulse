import { useState } from "react";
import type { Alert } from "../../model/alert";
import type { Me } from "../../model/user";
import { useTexts } from "../shared/language";
import { useMinute } from "../shared/useMinute";
import { useVehicleList } from "../vehicles/useVehicleList";
import { AttendDialog } from "./AttendDialog";
import { SosRow } from "./SosRow";
import { SOS_TEXTS } from "./texts";
import { useLiveAlerts, useOpenSos } from "./useOpenSos";
import { sentHere } from "./useSendSos";
import { useSiren } from "./useSiren";

const POLL_MILLIS = 15_000;

/** Red band of the admin and the owner, on every screen until an admin attends the SOS (FTW-187). */
export function SosBand({ accessToken, me }: { accessToken: string; me: Me }) {
  const t = useTexts(SOS_TEXTS);
  const vehicles = useVehicleList(accessToken).data;
  const sos = useOpenSos(accessToken, POLL_MILLIS);
  useLiveAlerts(accessToken, me, vehicles);
  useMinute();
  const [attending, setAttending] = useState<Alert | null>(null);
  const [muted, setMuted] = useState<string[]>([]);
  // The admin of a Personal account is the person in the vehicle.
  const silent = ({ id, vehicleId }: Alert) => muted.includes(id) || sentHere.get(vehicleId) === null || sentHere.get(vehicleId) === id;
  const loud = me.plan !== "PERSONAL" && !sos.every(silent);
  useSiren(loud);

  if (sos.length === 0) return null;
  const vehicleOf = (alert: Alert) => vehicles.find(({ id }) => id === alert.vehicleId);
  return (
    <>
      <section className="fp-sosband" aria-label={t.band}>
        {sos.map((alert, index) => (
          <SosRow
            key={alert.id}
            alert={alert}
            vehicle={vehicleOf(alert)}
            onMute={loud && index === 0 ? () => setMuted(sos.map(({ id }) => id)) : undefined}
            onAttend={me.role === "ACCOUNT_ADMIN" ? () => setAttending(alert) : undefined}
          />
        ))}
      </section>
      {attending && (
        <AttendDialog
          accessToken={accessToken}
          alert={attending}
          plate={vehicleOf(attending)?.plate ?? t.theVehicle}
          onClose={() => setAttending(null)}
        />
      )}
    </>
  );
}
