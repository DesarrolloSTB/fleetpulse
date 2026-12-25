import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { Customer, SavedRoute, Trip, TripRouteInput } from "../../model/trips";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { changeTripRoutes, planTrip } from "../../services/tripService";
import { Dialog } from "../shared/Dialog";
import { RoutePicker, toRow } from "./RoutePicker";

function errorMessage(error: unknown): string {
  switch (error instanceof ApiError ? error.code : undefined) {
    case "VEHICLE_NOT_FOUND":
    case "CUSTOMER_NOT_FOUND":
    case "ROUTE_NOT_FOUND":
      return "The vehicle, customer or route was not found.";
    case "INVALID_TRIP_STATUS":
      return "The trip status changed. Refresh and try again.";
    case "PLAN_NOT_ALLOWED":
      return "Your account cannot plan trips.";
    case "ACCOUNT_READ_ONLY":
      return "Your account is read-only until the payment is made.";
    default:
      return "Could not plan the trip. Try again.";
  }
}

export interface TripFormProps {
  accessToken: string;
  /** With a trip, the form changes its pending routes. Without it, it plans a new trip. */
  start: { title: string; trip?: Trip; vehicleId?: string; routes: TripRouteInput[] };
  vehicles: Vehicle[];
  customers: Customer[];
  routes: SavedRoute[];
  onClose: () => void;
}

// View: window to plan, change, repeat or return a trip (FTW-242).
export function TripForm({ accessToken, vehicles, customers, routes, start, onClose }: TripFormProps) {
  const queryClient = useQueryClient();
  const [initialRows] = useState(() => start.routes.map(toRow));
  const [rows, setRows] = useState(initialRows);
  const save = useMutation({
    mutationFn: (vehicleId: string) => {
      const inputs = rows.map(({ routeId, customerId, reverse }) => ({ routeId, customerId, reverse }));
      return start.trip
        ? changeTripRoutes(accessToken, start.trip.id, inputs)
        : planTrip(accessToken, { vehicleId, routes: inputs });
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["trips"] });
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    save.mutate(String(form.get("vehicleId")));
  }

  // Only a trip on the road can lose all its pending routes. A planned one is canceled instead.
  const ready = start.trip?.status === "ACTIVE" || (rows.length > 0 && (!!start.trip || vehicles.length > 0));
  return (
    <Dialog
      title={start.title}
      onClose={onClose}
      onSubmit={submit}
      changed={rows !== initialRows}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={!ready || save.isPending}>
            {start.trip ? "Save changes" : "Plan trip"}
          </Button>
        </>
      }
    >
      {start.trip ? (
        <p>The routes that already started stay the same.</p>
      ) : (
        <label>
          Vehicle
          <select name="vehicleId" defaultValue={start.vehicleId} required>
            {vehicles.map((vehicle) => (
              <option key={vehicle.id} value={vehicle.id}>
                {vehicle.plate}
              </option>
            ))}
          </select>
        </label>
      )}
      <RoutePicker value={rows} onChange={setRows} routes={routes} customers={customers} />
      {routes.length === 0 && <p>Save a route in Saved routes before planning a trip.</p>}
      {!start.trip && vehicles.length === 0 && <p>Add a vehicle before planning a trip.</p>}
      {save.error && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(save.error)}
        </p>
      )}
    </Dialog>
  );
}
