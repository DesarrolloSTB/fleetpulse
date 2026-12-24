import { Button } from "@fleetpulse/ui";
import type { Trip, TripStatus } from "../../model/trips";
import { placeLabel, timeLabel } from "../shared/format";

export const STATUS_LABELS: Record<TripStatus, string> = {
  PLANNED: "Planned",
  ACTIVE: "Active",
  ARRIVED: "Arrived",
  ENDED: "Ended",
};

export type TripAction = "start" | "arrive" | "end";

export interface TripTableProps {
  rows: Trip[];
  onAction: (trip: Trip, action: TripAction) => void;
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
export function TripTable({ rows, onAction, onShare }: TripTableProps) {
  return (
    <table className="fp-table">
      <caption className="fp-sr-only">Trips</caption>
      <thead>
        <tr>
          {["Plate", "Customer", "Route", "Status", "Times"].map((column) => (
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
        {rows.map((trip) => (
          <tr key={trip.id}>
            <td data-label="Plate" className="fp-nowrap">{trip.vehiclePlate}</td>
            <td data-label="Customer">{trip.customerName}</td>
            <td data-label="Route">
              {placeLabel(trip.origin)} → {placeLabel(trip.destination)}
            </td>
            <td data-label="Status">
              <span className="fp-tag">{STATUS_LABELS[trip.status]}</span>
              {trip.arrivedFar && <span className="fp-tag fp-tag--pending">Far from the destination</span>}
            </td>
            <td data-label="Times">
              <span className="fp-trip-times">
                {times(trip).map((time) => <small key={time}>{time}</small>)}
              </span>
            </td>
            <td>
              <div className="fp-actions">
                {trip.status === "PLANNED" && (
                  <Button type="button" variant="secondary" onClick={() => onAction(trip, "start")}>
                    Start trip
                  </Button>
                )}
                {trip.status === "ACTIVE" && (
                  <Button type="button" variant="secondary" onClick={() => onAction(trip, "arrive")}>
                    Mark as arrived
                  </Button>
                )}
                {trip.status !== "ENDED" && (
                  <>
                    <Button type="button" variant="secondary" onClick={() => onAction(trip, "end")}>
                      {trip.status === "PLANNED" ? "Cancel trip" : "End trip"}
                    </Button>
                    <Button type="button" variant="secondary" onClick={() => onShare(trip)}>
                      Share link
                    </Button>
                  </>
                )}
              </div>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
