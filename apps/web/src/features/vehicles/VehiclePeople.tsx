import type { User } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { FormGroup, FormRow } from "../shared/FormRows";
import { useTexts } from "../shared/language";
import { VEHICLE_DIALOG_TEXTS } from "./dialogTexts";
import { VehicleOwners } from "./VehicleOwners";

/** Who drives the vehicle and who owns it (FTW-368). */
export function VehiclePeople({ vehicle, users }: { vehicle?: Vehicle; users: User[] }) {
  const t = useTexts(VEHICLE_DIALOG_TEXTS);
  const driver = vehicle?.driverId ?? "";
  return (
    <>
      <FormGroup title={t.people}>
        <FormRow label={t.driver}>
          <select name="driverId" defaultValue={driver}>
            <option value="">{t.nobody}</option>
            {users
              .filter((user) => user.role === "DRIVER" || user.id === driver)
              .map(({ id = "", name, vehicleIds = [] }) => {
                // A driver has one vehicle: the admin frees it first.
                const busy = id !== driver && vehicleIds.length > 0;
                return (
                  <option key={id} value={id} disabled={busy}>
                    {busy ? t.busy(name) : name}
                  </option>
                );
              })}
          </select>
        </FormRow>
      </FormGroup>
      <VehicleOwners vehicle={vehicle} users={users} />
    </>
  );
}
