import { Button } from "@fleetpulse/ui";
import type { Trip } from "../../model/trips";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { TripItem } from "./TripItem";
import { currentRoute, pendingInputs, repeatInputs, returnInputs } from "./tripCard";
import type { TripFormProps } from "./TripForm";

export type TripAction = "start" | "arrive" | "cancelRoute" | "end";

type MenuItem = [label: string, run: () => void];

export interface TripListProps {
  trips: Trip[];
  /** Live rows of the vehicles: where each one is, and its silhouette. */
  vehicles: VehicleRow[];
  onAction: (trip: Trip, action: TripAction) => void;
  onForm: (start: TripFormProps["start"]) => void;
  onShare: (trip: Trip) => void;
}

// View: the trips of the account, one card for each (FTW-249).
export function TripList({ trips, vehicles, onForm, onAction, onShare }: TripListProps) {
  /** The first one is the button of the card and the others go in its menu. */
  function actions(trip: Trip): [MenuItem, ...MenuItem[]] {
    const { vehicleId } = trip;
    const step = (label: string, action: TripAction): MenuItem => [label, () => onAction(trip, action)];
    const change: MenuItem = [
      "Change routes",
      () => onForm({ title: "Change routes", trip, routes: pendingInputs(trip) }),
    ];
    const share: MenuItem[] = trip.routes.some((route) => route.customerId)
      ? [["Share link", () => onShare(trip)]]
      : [];
    if (trip.status === "PLANNED") return [step("Start trip", "start"), change, ...share, step("Cancel trip", "end")];
    if (trip.status === "ACTIVE" && currentRoute(trip))
      return [step("Mark as arrived", "arrive"), change, ...share, step("Cancel route", "cancelRoute"), step("End trip", "end")];
    if (trip.status === "ACTIVE") return [step("Start next route", "start"), change, ...share, step("End trip", "end")];
    return [
      ["Repeat", () => onForm({ title: "Repeat trip", vehicleId, routes: repeatInputs(trip) })],
      ["Return trip", () => onForm({ title: "Return trip", vehicleId, routes: returnInputs(trip) })],
      ...(trip.status === "ARRIVED" ? [...share, step("End trip", "end")] : []),
    ];
  }

  return (
    <section className="fp-trips" aria-label="Trips">
      {trips.map((trip) => {
        const [[label, run], ...more] = actions(trip);
        const menu = `menu-${trip.id}`;
        return (
          <TripItem key={trip.id} trip={trip} vehicle={vehicles.find(({ id }) => id === trip.vehicleId)}>
            <Button type="button" variant="secondary" onClick={run}>
              {label}
            </Button>
            <button type="button" className="fp-button fp-button--secondary" popoverTarget={menu}>
              More
            </button>
            <div className="fp-menu" id={menu} popover="auto">
              {more.map(([name, choose]) => (
                <button key={name} type="button" popoverTarget={menu} popoverTargetAction="hide" onClick={choose}>
                  {name}
                </button>
              ))}
            </div>
          </TripItem>
        );
      })}
    </section>
  );
}
