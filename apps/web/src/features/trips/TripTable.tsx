import { Button } from "@fleetpulse/ui";
import type { Trip, TripRoute, TripStatus } from "../../model/trips";
import { placeLabel, timeLabel } from "../shared/format";
import { currentRoute, nextRoute, pendingInputs, repeatInputs, returnInputs } from "./tripCard";
import type { TripFormProps } from "./TripForm";

export const STATUS_LABELS: Record<TripStatus, string> = {
  PLANNED: "Planned",
  ACTIVE: "Active",
  ARRIVED: "Arrived",
  ENDED: "Ended",
};

const ROUTE_LABELS: Record<TripRoute["status"], string> = {
  PLANNED: "Planned",
  ACTIVE: "In progress",
  ARRIVED: "Arrived",
  CANCELED: "Canceled",
};

export type TripAction = "start" | "arrive" | "cancelRoute" | "end";

const Tag = ({ state, label }: { state: string; label: string }) => (
  <span className={`fp-tag fp-tag--${state.toLowerCase()}`}>{label}</span>
);

type MenuItem = [label: string, run: () => void];

export interface TripTableProps {
  rows: Trip[];
  onAction: (trip: Trip, action: TripAction) => void;
  onForm: (start: TripFormProps["start"]) => void;
  onShare: (trip: Trip) => void;
}

function times(trip: Trip) {
  return [
    `Created ${timeLabel(trip.createdAt)}`,
    trip.startedAt && `Started ${timeLabel(trip.startedAt)}`,
    trip.arrivedAt && `Arrived ${timeLabel(trip.arrivedAt)}`,
    trip.endedAt && `Ended ${timeLabel(trip.endedAt)}`,
  ].filter(Boolean);
}

// View: trips of the account; on phones .fp-table turns each row into a card with data-label names.
export function TripTable({ rows, onForm, onAction, onShare }: TripTableProps) {
  /** The first one is the button of the row and the others go in its menu. */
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
    <table className="fp-table fp-table--compact">
      <caption className="fp-sr-only">Trips</caption>
      <thead>
        <tr>
          {["Plate", "Routes", "Status", "Times"].map((column) => (
            <th key={column} scope="col">
              {column}
            </th>
          ))}
          <th scope="col">
            <span className="fp-sr-only">Actions</span>
          </th>
        </tr>
      </thead>
      <tbody>
        {rows.map((trip) => {
          const [[label, run], ...more] = actions(trip);
          const next = currentRoute(trip) ? undefined : nextRoute(trip);
          return (
            <tr key={trip.id}>
              <td data-label="Plate" className="fp-nowrap">{trip.vehiclePlate}</td>
              <td data-label="Routes">
                <ol className="fp-trip-routes">
                  {trip.routes.map((route) => (
                    <li key={route.id} aria-current={route.status === "ACTIVE" ? "step" : undefined}>
                      <div>
                        {placeLabel(route.origin)} → {placeLabel(route.destination)}
                      </div>
                      <small>{route.customerName ?? "No customer"}</small>
                      {trip.status !== "PLANNED" && (
                        <Tag
                          state={route === next ? "next" : route.status}
                          label={route === next ? "Next" : ROUTE_LABELS[route.status]}
                        />
                      )}
                      {route.arrivedFar && <span className="fp-tag fp-tag--pending">Far from the destination</span>}
                    </li>
                  ))}
                </ol>
              </td>
              <td data-label="Status">
                <Tag state={trip.status} label={STATUS_LABELS[trip.status]} />
              </td>
              <td data-label="Times">
                <span className="fp-trip-times">
                  {times(trip).map((time) => <small key={time}>{time}</small>)}
                </span>
              </td>
              <td>
                <div className="fp-actions">
                  <Button type="button" variant="secondary" onClick={run}>
                    {label}
                  </Button>
                  <button type="button" className="fp-button fp-button--secondary" popoverTarget={`menu-${trip.id}`}>
                    More
                  </button>
                  <div className="fp-menu" id={`menu-${trip.id}`} popover="auto">
                    {more.map(([name, choose]) => (
                      <button
                        key={name}
                        type="button"
                        popoverTarget={`menu-${trip.id}`}
                        popoverTargetAction="hide"
                        onClick={choose}
                      >
                        {name}
                      </button>
                    ))}
                  </div>
                </div>
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
  );
}
