import type { Role, User } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { FormGroup, FormRow } from "../shared/FormRows";
import { useTexts } from "../shared/language";
import { VEHICLE_DIALOG_TEXTS } from "./dialogTexts";

/** Who drives the vehicle and who owns it (FTW-368). */
export function VehiclePeople({ vehicle, users }: { vehicle?: Vehicle; users: User[] }) {
  const t = useTexts(VEHICLE_DIALOG_TEXTS);
  const select = (name: string, role: Role, current = "") => (
    <select name={name} defaultValue={current}>
      <option value="">{t.nobody}</option>
      {users
        .filter((user) => user.role === role || user.id === current)
        .map(({ id = "", name: person, vehicleIds = [] }) => {
          // A driver has one vehicle: the admin frees it first.
          const busy = role === "DRIVER" && id !== current && vehicleIds.length > 0;
          return (
            <option key={id} value={id} disabled={busy}>
              {busy ? t.busy(person) : person}
            </option>
          );
        })}
    </select>
  );
  return (
    <FormGroup title={t.people}>
      <FormRow label={t.driver}>{select("driverId", "DRIVER", vehicle?.driverId ?? "")}</FormRow>
      <FormRow label={t.owner}>{select("ownerId", "VEHICLE_OWNER", vehicle?.ownerId ?? "")}</FormRow>
    </FormGroup>
  );
}
