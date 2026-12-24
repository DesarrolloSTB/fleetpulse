import { type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button, liquidGlass } from "@fleetpulse/ui";
import type { Customer, SavedRoute, TripInput } from "../../model/trips";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { planTrip } from "../../services/tripService";

function errorMessage(error: unknown): string {
  switch (error instanceof ApiError ? error.code : undefined) {
    case "VEHICLE_NOT_FOUND":
    case "CUSTOMER_NOT_FOUND":
    case "ROUTE_NOT_FOUND":
      return "The vehicle, customer or route was not found.";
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
  vehicles: Vehicle[];
  customers: Customer[];
  routes: SavedRoute[];
  onClose: () => void;
}

// View: side panel to plan a trip against a saved route (FTW-199).
export function TripForm({ accessToken, vehicles, customers, routes, onClose }: TripFormProps) {
  const queryClient = useQueryClient();
  const save = useMutation({
    mutationFn: (input: TripInput) => planTrip(accessToken, input),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["trips"] });
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    save.mutate({
      vehicleId: String(form.get("vehicleId")),
      customerId: String(form.get("customerId")),
      routeId: String(form.get("routeId")),
    });
  }

  const ready = vehicles.length > 0 && customers.length > 0 && routes.length > 0;
  return (
    <form className="fp-panel fp-glass" ref={liquidGlass} aria-label="Plan a trip" onSubmit={submit}>
      <h2 className="fp-panel__title">Plan a trip</h2>
      <label>
        Vehicle
        <select name="vehicleId" required>
          {vehicles.map((vehicle) => (
            <option key={vehicle.id} value={vehicle.id}>
              {vehicle.plate}
            </option>
          ))}
        </select>
      </label>
      <label>
        Customer
        <select name="customerId" required>
          {customers.map((customer) => (
            <option key={customer.id} value={customer.id}>
              {customer.name}
            </option>
          ))}
        </select>
      </label>
      <label>
        Saved route
        <select name="routeId" required>
          {routes.map((route) => (
            <option key={route.id} value={route.id}>
              {route.name}
            </option>
          ))}
        </select>
      </label>
      {customers.length === 0 && <p>Add a customer in Customers before planning a trip.</p>}
      {routes.length === 0 && <p>Save a route in Saved routes before planning a trip.</p>}
      {vehicles.length === 0 && <p>Add a vehicle before planning a trip.</p>}
      {save.error && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(save.error)}
        </p>
      )}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" onClick={onClose}>
          Cancel
        </Button>
        <Button type="submit" disabled={!ready || save.isPending}>
          Plan trip
        </Button>
      </div>
    </form>
  );
}
