import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, GlassPicker, VehicleIcon } from "@fleetpulse/ui";
import type { Vehicle, VehicleUpdateInput } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { fetchUsers } from "../../services/userService";
import { createVehicle, updateVehicle } from "../../services/vehicleService";
import { Dialog } from "../shared/Dialog";
import { FormGroup, FormRow } from "../shared/FormRows";
import { useLanguage, type Language } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { VEHICLE_DIALOG_TEXTS } from "./dialogTexts";
import { VehiclePeople } from "./VehiclePeople";
import { VehicleTypeChoice } from "./VehicleTypeChoice";

export interface AddVehicleFormProps {
  accessToken: string;
  /** The vehicle to edit; without it the form adds a new vehicle. */
  vehicle?: Vehicle;
  /** The plan has other users, who can drive or own the vehicle. */
  withPeople?: boolean;
  onClose: () => void;
}

function errorMessage(error: unknown, language: Language): string {
  const t = VEHICLE_DIALOG_TEXTS[language];
  const { code, details } = error instanceof ApiError ? error : {};
  if (code === "PLAN_LIMIT_REACHED") {
    const { maxVehicles, maxGpsVehicles } = details ?? {};
    return maxGpsVehicles === undefined ? t.limit(String(maxVehicles)) : t.gpsLimit(String(maxGpsVehicles));
  }
  if (code === "ACCOUNT_READ_ONLY") return SHARED_TEXTS[language].readOnly;
  return t.errors[code ?? ""] ?? t.notSaved;
}

// View: panel to add or edit a vehicle (FTW-193, FTW-368). On success it refreshes the lists and closes.
export function AddVehicleForm({ accessToken, vehicle, withPeople = false, onClose }: AddVehicleFormProps) {
  const [language] = useLanguage();
  const t = VEHICLE_DIALOG_TEXTS[language];
  const shared = SHARED_TEXTS[language];
  const queryClient = useQueryClient();
  const [type, setType] = useState(vehicle?.type ?? "CAR");
  const [device, setDevice] = useState(vehicle?.device.type ?? "GT06");
  const users = useQuery({ queryKey: ["users"], queryFn: () => fetchUsers(accessToken), enabled: withPeople }).data;
  const save = useMutation({
    mutationFn: (input: VehicleUpdateInput) => (vehicle?.id ? updateVehicle(accessToken, vehicle.id, input) : createVehicle(accessToken, input)),
    onSuccess: async () => {
      await Promise.all(["vehicles", "users"].map((key) => queryClient.invalidateQueries({ queryKey: [key] })));
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const value = (name: string) => String(form.get(name) ?? "").trim();
    // The phone id comes from the Android app (FTW-194): an edit keeps it while the GPS stays a phone.
    const phoneId = vehicle?.device.type === "PHONE" ? vehicle.device.imei : null;
    save.mutate({
      plate: value("plate"),
      type,
      model: value("model"),
      // PUT replaces the driver and the owners, so without their fields the edit sends the ones of now.
      driverId: users ? value("driverId") || null : vehicle?.driverId,
      ownerIds: users ? form.getAll("ownerIds").map(String) : vehicle?.ownerIds,
      device: { imei: device === "PHONE" ? phoneId : value("imei") || null, type: device },
      ...(value("speedLimit") && { speedLimit: Number(value("speedLimit")) }),
    });
  }

  return (
    <Dialog
      title={vehicle ? t.edit : t.add}
      side={{ picture: <VehicleIcon type={type} />, subtitle: vehicle?.plate }}
      onClose={onClose}
      onSubmit={submit}
      changed={device !== (vehicle?.device.type ?? "GT06")}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {shared.cancel}
          </Button>
          <Button type="submit" disabled={save.isPending}>
            {vehicle ? shared.save : t.add}
          </Button>
        </>
      }
    >
      <FormGroup title={t.vehicle}>
        <VehicleTypeChoice value={type} onChange={setType} />
        <FormRow label={t.plate}>
          <input name="plate" required maxLength={20} autoCapitalize="characters" defaultValue={vehicle?.plate} />
        </FormRow>
        <FormRow label={t.model}>
          <input name="model" required maxLength={100} defaultValue={vehicle?.model} />
        </FormRow>
        {vehicle && (
          <FormRow label={t.speedLimit}>
            <input name="speedLimit" type="number" min={1} max={200} defaultValue={vehicle.speedLimit} />
          </FormRow>
        )}
      </FormGroup>
      {users && <VehiclePeople vehicle={vehicle} users={users} />}
      <FormGroup title={t.device}>
        <div className="fp-group__pick">
          <GlassPicker
            label={t.device}
            options={[
              { value: "GT06", label: t.installed },
              { value: "PHONE", label: t.phone },
            ]}
            value={device}
            onChange={setDevice}
          />
        </div>
        {device === "PHONE" ? (
          <p className="fp-group__text">{t.phoneHelp}</p>
        ) : (
          <FormRow label="IMEI">
            <input
              name="imei"
              maxLength={20}
              inputMode="numeric"
              placeholder={shared.optional}
              defaultValue={vehicle?.device.type === "GT06" ? (vehicle.device.imei ?? "") : ""}
            />
          </FormRow>
        )}
      </FormGroup>
      {save.isError && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(save.error, language)}
        </p>
      )}
    </Dialog>
  );
}
