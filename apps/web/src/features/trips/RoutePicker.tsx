import { Button } from "@fleetpulse/ui";
import type { Customer, SavedRoute, TripRouteInput } from "../../model/trips";

const MAX_ROUTES = 20;

/** The key keeps each row while the routes change their order. */
export type RouteRow = TripRouteInput & { key: string };

export const toRow = (input: TripRouteInput): RouteRow => ({ ...input, key: crypto.randomUUID() });

interface RoutePickerProps {
  value: RouteRow[];
  onChange: (rows: RouteRow[]) => void;
  routes: SavedRoute[];
  customers: Customer[];
}

// View: the routes of a trip, in order, each one with its customer and direction (FTW-242).
export function RoutePicker({ value, onChange, routes, customers }: RoutePickerProps) {
  const change = (key: string, fields: Partial<TripRouteInput>) =>
    onChange(value.map((row) => (row.key === key ? { ...row, ...fields } : row)));
  const swap = (one: number, other: number) =>
    onChange(value.map((row, i) => (i === one ? value[other]! : i === other ? value[one]! : row)));

  return (
    <>
      {value.map((row, i) => (
        <fieldset className="fp-route-picker" key={row.key}>
          <legend>Route {i + 1}</legend>
          <label>
            Saved route
            <select value={row.routeId} onChange={(event) => change(row.key, { routeId: event.target.value })}>
              {routes.map((route) => (
                <option key={route.id} value={route.id}>
                  {route.name}
                </option>
              ))}
            </select>
          </label>
          <label>
            Customer
            <select
              value={row.customerId ?? ""}
              onChange={(event) => change(row.key, { customerId: event.target.value || null })}
            >
              <option value="">No customer</option>
              {customers.map((customer) => (
                <option key={customer.id} value={customer.id}>
                  {customer.name}
                </option>
              ))}
            </select>
          </label>
          <label className="fp-panel__check">
            <input
              type="checkbox"
              checked={row.reverse}
              onChange={(event) => change(row.key, { reverse: event.target.checked })}
            />
            Opposite direction
          </label>
          <div className="fp-route-picker__order">
            <button type="button" aria-label={`Move route ${i + 1} up`} disabled={i === 0} onClick={() => swap(i, i - 1)}>
              ↑
            </button>
            <button
              type="button"
              aria-label={`Move route ${i + 1} down`}
              disabled={i === value.length - 1}
              onClick={() => swap(i, i + 1)}
            >
              ↓
            </button>
            <button
              type="button"
              aria-label={`Remove route ${i + 1}`}
              onClick={() => onChange(value.filter((other) => other !== row))}
            >
              Remove
            </button>
          </div>
        </fieldset>
      ))}
      <Button
        type="button"
        variant="secondary"
        disabled={routes.length === 0 || value.length >= MAX_ROUTES}
        onClick={() => onChange([...value, toRow({ routeId: routes[0]!.id, reverse: false })])}
      >
        Add route
      </Button>
    </>
  );
}
