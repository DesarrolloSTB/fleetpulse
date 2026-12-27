import { SosButton } from "../sos/SosButton";
import { usePhoneGps } from "../vehicles/usePhoneGps";
import type { VehicleRow } from "../vehicles/vehicleRow";

/** While this phone is the GPS of a vehicle, its SOS is always over the map, as for a driver (FTW-345). */
export function AboardSos({ rows, accessToken }: { rows: VehicleRow[]; accessToken: string }) {
  const { status } = usePhoneGps();
  const row = status?.state === "collecting" ? rows.find(({ plate }) => plate === status.plate) : undefined;
  return row && <SosButton accessToken={accessToken} vehicle={row} className="fp-sos" />;
}
