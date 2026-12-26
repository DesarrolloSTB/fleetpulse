import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { Vehicle, VehicleInput, VehicleUpdateInput } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { archiveVehicle, createVehicle, updateVehicle } from "../../services/vehicleService";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { Dialog } from "../shared/Dialog";

export interface AddVehicleFormProps {
  accessToken: string;
  /** The vehicle to edit; without it the form adds a new vehicle. */
  vehicle?: Vehicle;
  onClose: () => void;
}

const VEHICLE_TYPES = [
  { value: "CAR", label: "Car" },
  { value: "PICKUP", label: "Pickup" },
  { value: "TRUCK", label: "Truck" },
  { value: "BUS", label: "Bus" },
  { value: "MOTORCYCLE", label: "Motorcycle" },
];

const DEVICE_TYPES = [
  { value: "GT06", label: "WanWay GS10G" },
  { value: "PHONE", label: "Phone" },
];

function errorMessage(error: unknown): string {
  const code = error instanceof ApiError ? error.code : undefined;
  switch (code) {
    case "PLATE_TAKEN":
      return "This plate is already registered.";
    case "IMEI_TAKEN":
      return "This IMEI is already registered. Check the digits on the device label.";
    case "PLAN_LIMIT_REACHED": {
      const { maxVehicles, maxGpsVehicles } = (error as ApiError).details ?? {};
      return maxGpsVehicles === undefined
        ? `You reached your limit of ${String(maxVehicles)} vehicles. Pay for more in Subscription.`
        : `You paid for ${String(maxGpsVehicles)} GPS vehicles. Pay for one more or use a phone.`;
    }
    case "ACCOUNT_READ_ONLY":
      return "Your account is read-only until the payment is made.";
    default:
      return "Could not save the vehicle. Try again.";
  }
}

function archiveErrorMessage(error: unknown): string {
  const code = error instanceof ApiError ? error.code : undefined;
  if (code === "VEHICLE_HAS_TRIPS") return "This vehicle has active or planned trips. End them before archiving.";
  if (code === "ACCOUNT_READ_ONLY") return "Your account is read-only until the payment is made.";
  return "Could not archive the vehicle. Try again.";
}

// View: window of Figma screen 11b, to add or edit (FTW-193). On success it refreshes the list and closes.
export function AddVehicleForm({ accessToken, vehicle, onClose }: AddVehicleFormProps) {
  const queryClient = useQueryClient();
  const [type, setType] = useState(vehicle?.device.type ?? "GT06");
  const [watch, setWatch] = useState(vehicle?.watch ?? false);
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
      if (type === "GT06") input.watch = watch;
    }
    mutation.mutate(input);
  }

  const title = vehicle ? "Edit vehicle" : "Add vehicle";
  return (
    <>
      <Dialog
        title={title}
        onClose={onClose}
        onSubmit={submit}
        actions={
          <>
            <Button type="button" variant="secondary" onClick={onClose}>
              Cancel
            </Button>
            <Button type="submit" disabled={mutation.isPending}>
              {vehicle ? "Save" : "Add vehicle"}
            </Button>
          </>
        }
      >
        <fieldset>
          <legend>Vehicle</legend>
          <label>
            Plate
            <input name="plate" required maxLength={20} defaultValue={vehicle?.plate} />
          </label>
          <label>
            Type
            <select name="vehicleType" defaultValue={vehicle?.type}>
              {VEHICLE_TYPES.map(({ value, label }) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <label>
            Model
            <input name="model" required maxLength={100} defaultValue={vehicle?.model} />
          </label>
          {vehicle && (
            <label>
              Speed limit (km/h)
              <input name="speedLimit" type="number" min={1} max={200} defaultValue={vehicle.speedLimit} />
            </label>
          )}
        </fieldset>
        <fieldset>
          <legend>GPS</legend>
          <label>
            GPS device
            <select value={type} onChange={(event) => setType(event.target.value as typeof type)}>
              {DEVICE_TYPES.map(({ value, label }) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          {type === "PHONE" ? (
            <small>Log in to the Android app on that phone and press Use this phone as GPS.</small>
          ) : (
            <label>
              IMEI of the GPS device (optional)
              <input
                name="imei"
                maxLength={20}
                inputMode="numeric"
                defaultValue={vehicle?.device.type === "GT06" ? (vehicle.device.imei ?? "") : ""}
              />
            </label>
          )}
          {type !== "PHONE" && <small>Leave it empty until the technician installs the GPS.</small>}
          {vehicle && type === "GT06" && (
            <label className="fp-panel__check">
              <input type="checkbox" checked={watch} onChange={(event) => setWatch(event.target.checked)} />
              Tell me if the engine is turned on
            </label>
          )}
        </fieldset>
        {vehicle?.id && (
          <Button type="button" variant="secondary" onClick={() => setConfirmArchive(true)}>
            Archive vehicle
          </Button>
        )}
        {mutation.isError && (
          <p className="fp-panel__error" role="alert">
            {errorMessage(mutation.error)}
          </p>
        )}
      </Dialog>
      {confirmArchive && vehicle && (
        <ConfirmDialog
          title="Archive vehicle"
          message={`Archive ${vehicle.plate}? Its history, alerts and past trips stay, and its GPS is freed. This frees a vehicle slot in your plan; if you want to lower your paid count, change it in Subscription.`}
          confirmLabel="Archive"
          busy={archiveMutation.isPending}
          error={archiveMutation.isError ? archiveErrorMessage(archiveMutation.error) : null}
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
