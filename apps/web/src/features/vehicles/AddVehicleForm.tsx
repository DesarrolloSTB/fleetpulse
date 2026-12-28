import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { Vehicle, VehicleInput, VehicleUpdateInput } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { archiveVehicle, createVehicle, updateVehicle } from "../../services/vehicleService";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { Dialog } from "../shared/Dialog";
import { useLanguage, type Language } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { VEHICLE_DIALOG_TEXTS } from "./dialogTexts";

export interface AddVehicleFormProps {
  accessToken: string;
  /** The vehicle to edit; without it the form adds a new vehicle. */
  vehicle?: Vehicle;
  onClose: () => void;
}

const VEHICLE_TYPES = ["CAR", "PICKUP", "TRUCK", "BUS", "MOTORCYCLE"] as const;

function errorMessage(error: unknown, language: Language): string {
  const t = VEHICLE_DIALOG_TEXTS[language];
  const code = error instanceof ApiError ? error.code : undefined;
  switch (code) {
    case "PLATE_TAKEN":
      return t.plateTaken;
    case "IMEI_TAKEN":
      return t.imeiTaken;
    case "PLAN_LIMIT_REACHED": {
      const { maxVehicles, maxGpsVehicles } = (error as ApiError).details ?? {};
      return maxGpsVehicles === undefined
        ? t.limit(String(maxVehicles))
        : t.gpsLimit(String(maxGpsVehicles));
    }
    case "ACCOUNT_READ_ONLY":
      return SHARED_TEXTS[language].readOnly;
    default:
      return t.notSaved;
  }
}

function archiveErrorMessage(error: unknown, language: Language): string {
  const t = VEHICLE_DIALOG_TEXTS[language];
  const code = error instanceof ApiError ? error.code : undefined;
  if (code === "VEHICLE_HAS_TRIPS") return t.hasTrips;
  if (code === "VEHICLE_HAS_SOS") return t.hasSos;
  if (code === "ACCOUNT_READ_ONLY") return SHARED_TEXTS[language].readOnly;
  return t.notArchived;
}

// View: window of Figma screen 11b, to add or edit (FTW-193). On success it refreshes the list and closes.
export function AddVehicleForm({ accessToken, vehicle, onClose }: AddVehicleFormProps) {
  const [language] = useLanguage();
  const t = VEHICLE_DIALOG_TEXTS[language];
  const shared = SHARED_TEXTS[language];
  const queryClient = useQueryClient();
  const [type, setType] = useState(vehicle?.device.type ?? "GT06");
  const [confirmArchive, setConfirmArchive] = useState(false);
  const mutation = useMutation({
    mutationFn: (input: VehicleUpdateInput) =>
      vehicle?.id ? updateVehicle(accessToken, vehicle.id, input) : createVehicle(accessToken, input),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["vehicles"] });
      onClose();
    },
  });
  const archiveMutation = useMutation({
    mutationFn: () => archiveVehicle(accessToken, vehicle!.id!),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["vehicles"] });
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const value = (name: string) => String(form.get(name)).trim();
    // PUT replaces the driver and the owner, so the edit sends the ones the vehicle has.
    // The phone id comes from the Android app (FTW-194): an edit keeps it while the GPS stays a phone.
    const input: VehicleUpdateInput = {
      plate: value("plate"),
      type: value("vehicleType") as VehicleInput["type"],
      model: value("model"),
      driverId: vehicle?.driverId,
      ownerId: vehicle?.ownerId,
      device: {
        imei: type === "PHONE" ? (vehicle?.device.type === "PHONE" ? vehicle.device.imei : null) : value("imei") || null,
        type: type as VehicleInput["device"]["type"],
      },
    };
    if (vehicle) {
      const speedLimit = value("speedLimit");
      if (speedLimit !== "") input.speedLimit = Number(speedLimit);
    }
    mutation.mutate(input);
  }

  return (
    <>
      <Dialog
        title={vehicle ? t.edit : t.add}
        onClose={onClose}
        onSubmit={submit}
        actions={
          <>
            <Button type="button" variant="secondary" onClick={onClose}>
              {shared.cancel}
            </Button>
            <Button type="submit" disabled={mutation.isPending}>
              {vehicle ? shared.save : t.add}
            </Button>
          </>
        }
      >
        <fieldset>
          <legend>{t.vehicle}</legend>
          <label>
            {t.plate}
            <input name="plate" required maxLength={20} defaultValue={vehicle?.plate} />
          </label>
          <label>
            {t.type}
            <select name="vehicleType" defaultValue={vehicle?.type}>
              {VEHICLE_TYPES.map((value) => (
                <option key={value} value={value}>
                  {t.types[value]}
                </option>
              ))}
            </select>
          </label>
          <label>
            {t.model}
            <input name="model" required maxLength={100} defaultValue={vehicle?.model} />
          </label>
          {vehicle && (
            <label>
              {t.speedLimit}
              <input name="speedLimit" type="number" min={1} max={200} defaultValue={vehicle.speedLimit} />
            </label>
          )}
        </fieldset>
        <fieldset>
          <legend>GPS</legend>
          <label>
            {t.device}
            <select value={type} onChange={(event) => setType(event.target.value as typeof type)}>
              <option value="GT06">WanWay GS10G</option>
              <option value="PHONE">{t.phone}</option>
            </select>
          </label>
          {type === "PHONE" ? (
            <small>{t.phoneHelp}</small>
          ) : (
            <label>
              {t.imei}
              <input
                name="imei"
                maxLength={20}
                inputMode="numeric"
                defaultValue={vehicle?.device.type === "GT06" ? (vehicle.device.imei ?? "") : ""}
              />
            </label>
          )}
          {type !== "PHONE" && <small>{t.imeiHelp}</small>}
        </fieldset>
        {vehicle?.id && (
          <Button type="button" variant="secondary" onClick={() => setConfirmArchive(true)}>
            {t.archiveTitle}
          </Button>
        )}
        {mutation.isError && (
          <p className="fp-panel__error" role="alert">
            {errorMessage(mutation.error, language)}
          </p>
        )}
      </Dialog>
      {confirmArchive && vehicle && (
        <ConfirmDialog
          title={t.archiveTitle}
          message={t.archiveText(vehicle.plate)}
          confirmLabel={t.archive}
          busy={archiveMutation.isPending}
          error={archiveMutation.isError ? archiveErrorMessage(archiveMutation.error, language) : null}
          onConfirm={() => archiveMutation.mutate()}
          onCancel={() => {
            archiveMutation.reset();
            setConfirmArchive(false);
          }}
        />
      )}
    </>
  );
}
