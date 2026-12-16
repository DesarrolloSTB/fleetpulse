import type { FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { VehicleInput } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { createVehicle } from "../../services/vehicleService";

export interface AddVehicleFormProps {
  accessToken: string;
  onClose: () => void;
}

// The API still names the hardware GPS COBAN; FTW-170 changes it to the WanWay GS10G (GT06).
const DEVICE_TYPES = [
  { value: "COBAN", label: "WanWay GS10G" },
  { value: "PHONE", label: "Phone (Personal only)" },
];
const OWNERSHIPS = [
  { value: "BOUGHT", label: "Bought" },
  { value: "RENTED", label: "Rented" },
  { value: "CUSTOMER", label: "Customer's own" },
];

function errorMessage(error: unknown): string {
  const code = error instanceof ApiError ? error.code : undefined;
  switch (code) {
    case "PLATE_TAKEN":
      return "This plate is already registered.";
    case "IMEI_TAKEN":
      return "This IMEI is already registered. Check the digits on the device label.";
    case "PLAN_LIMIT_REACHED":
      return `Your plan allows ${String((error as ApiError).details?.maxVehicles)} vehicles. Change your plan to add more.`;
    case "ACCOUNT_READ_ONLY":
      return "Your account is read-only until the payment is made.";
    case "DEVICE_NOT_ALLOWED":
      return "Your plan needs a hardware GPS (WanWay GS10G).";
    default:
      return "Could not add the vehicle. Try again.";
  }
}

// View: side panel of Figma screen 11b. On success it refreshes the vehicle list and closes.
export function AddVehicleForm({ accessToken, onClose }: AddVehicleFormProps) {
  const queryClient = useQueryClient();
  const mutation = useMutation({
    mutationFn: (input: VehicleInput) => createVehicle(accessToken, input),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["vehicles"] });
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const value = (name: string) => String(form.get(name)).trim();
    mutation.mutate({
      plate: value("plate"),
      model: value("model"),
      device: {
        imei: value("imei"),
        type: value("type") as VehicleInput["device"]["type"],
        ownership: value("ownership") as VehicleInput["device"]["ownership"],
      },
    });
  }

  return (
    <form className="fp-panel" aria-label="Add vehicle" onSubmit={submit}>
      <h2 className="fp-panel__title">Add vehicle</h2>
      <label>
        Plate
        <input name="plate" required maxLength={20} />
      </label>
      <label>
        Model
        <input name="model" required maxLength={100} />
      </label>
      <label>
        GPS device
        <select name="type">
          {DEVICE_TYPES.map(({ value, label }) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </label>
      <label>
        IMEI of the GPS device
        <input name="imei" required maxLength={20} inputMode="numeric" />
      </label>
      <label>
        GPS origin
        <select name="ownership">
          {OWNERSHIPS.map(({ value, label }) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </label>
      {mutation.isError && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(mutation.error)}
        </p>
      )}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" onClick={onClose}>
          Cancel
        </Button>
        <Button type="submit" disabled={mutation.isPending}>
          Add vehicle
        </Button>
      </div>
    </form>
  );
}
