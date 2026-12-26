import { useEffect, useReducer } from "react";
import { Button, StatusBadge } from "@fleetpulse/ui";
import truckIcon from "../../assets/truck.svg";
import { timeAgo } from "../shared/format";
import { VehicleIcon } from "./VehicleIcon";
import type { VehicleListState } from "./useVehicleList";
import type { VehicleRow } from "./vehicleRow";

export interface VehicleListViewProps {
  /** "cards" for the side panel of the live map, "table" for the Vehicles screen (Figma screens 4 and 11). */
  variant: "cards" | "table";
  state: VehicleListState;
  rows: VehicleRow[];
  onRetry: () => void;
  onSignIn: () => void;
  /** Cards only: the vehicle whose panel is open, and what to do when a card is picked. */
  selectedId?: string | null;
  onSelect?: (id: string) => void;
  /** Table only: given to the account admin, it adds an Edit button to each row (FTW-193). */
  onEdit?: (id: string) => void;
  /** Table only: given to the account admin when viewing archived vehicles (FTW-203). */
  onRestore?: (id: string) => void;
  restoringId?: string | null;
  restoreError?: string | null;
}

const COLUMNS = ["Plate", "Model", "Device type", "Status", "Speed", "Last position"];

/** The complete date is in the detail of the vehicle (FTW-286). */
const lastPosition = (row: VehicleRow) => (row.recordedAt ? timeAgo(row.recordedAt) : row.lastPosition);

// View: only draws the state it receives from useVehicleList.
export function VehicleListView({
  variant,
  state,
  rows,
  onRetry,
  onSignIn,
  selectedId = null,
  onSelect,
  onEdit,
  onRestore,
  restoringId = null,
  restoreError = null,
}: VehicleListViewProps) {
  // Draws again each minute: a vehicle that stops reporting must not stay in "now".
  const [, redraw] = useReducer((count: number) => count + 1, 0);
  useEffect(() => {
    const timer = setInterval(redraw, 60_000);
    return () => clearInterval(timer);
  }, []);

  if (state === "loading") {
    // Skeleton rows instead of a spinner, as in the Figma loading state.
    return (
      <div className="fp-skeleton" aria-busy="true">
        <p className="fp-sr-only" role="status">
          Loading vehicles…
        </p>
        {[0, 1, 2, 3].map((index) => (
          <span key={index} className="fp-skeleton__row" />
        ))}
      </div>
    );
  }
  if (state === "unauthorized") {
    return (
      <div className="fp-state" role="alert">
        <p>Your session expired.</p>
        <Button type="button" onClick={onSignIn}>
          Sign in again
        </Button>
      </div>
    );
  }
  if (state === "error") {
    return (
      <div className="fp-state" role="alert">
        <p>Could not load the vehicles.</p>
        <Button type="button" onClick={onRetry}>
          Retry
        </Button>
      </div>
    );
  }
  if (state === "empty") {
    return (
      <div className="fp-state">
        <span className="fp-state__icon" aria-hidden="true">
          <span className="fp-icon" style={{ maskImage: `url("${truckIcon}")` }} />
        </span>
        <p className="fp-state__title" role="status">
          {onRestore ? "No archived vehicles." : "No vehicles yet."}
        </p>
        {!onRestore && <p>Your vehicles appear here and on the map as soon as their GPS sends a position.</p>}
      </div>
    );
  }

  if (variant === "cards") {
    return (
      <ul className="fp-vehicle-cards">
        {rows.map((row) => (
          <li key={row.id}>
            {/* A button, so the keyboard selects the vehicle the same way as a click (FTW-178). */}
            <button
              type="button"
              className="fp-vehicle-card"
              aria-pressed={row.id === selectedId}
              onClick={() => onSelect?.(row.id)}
            >
              <span className="fp-vehicle-card__line">
                <VehicleIcon type={row.type} />
                <strong>{row.plate}</strong>
                <StatusBadge status={row.status} />
              </span>
              <span className="fp-vehicle-card__line fp-vehicle-card__meta">
                <span title={row.model}>
                  {row.speed} · {row.model}
                </span>
                <span>{lastPosition(row)}</span>
              </span>
            </button>
          </li>
        ))}
      </ul>
    );
  }

  const hasActions = Boolean(onEdit || onRestore);
  return (
    <>
      {restoreError && (
        <p className="fp-panel__error" role="alert">
          {restoreError}
        </p>
      )}
      <table className="fp-table fp-table--compact">
        <caption className="fp-sr-only">Vehicles</caption>
        <thead>
          <tr>
            {COLUMNS.map((column) => (
              <th key={column} scope="col">
                {column}
              </th>
            ))}
            {hasActions && (
              <th scope="col">
                <span className="fp-sr-only">Actions</span>
              </th>
            )}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.id}>
              {/* data-label names each cell when the table becomes cards on phones. */}
              <td data-label="Plate">{row.plate}</td>
              <td data-label="Model">{row.model}</td>
              <td data-label="Device type">
                <span className="fp-tag">{row.deviceType}</span>
                {row.pending && <span className="fp-tag fp-tag--pending">{row.pending}</span>}
              </td>
              <td data-label="Status">
                <StatusBadge status={row.status} />
              </td>
              <td data-label="Speed">{row.speed}</td>
              <td data-label="Last position">{lastPosition(row)}</td>
              {hasActions && (
                <td>
                  {onEdit && (
                    <Button type="button" variant="secondary" onClick={() => onEdit(row.id)}>
                      Edit
                    </Button>
                  )}
                  {onRestore && (
                    <Button
                      type="button"
                      variant="secondary"
                      disabled={restoringId === row.id}
                      onClick={() => onRestore(row.id)}
                    >
                      Restore
                    </Button>
                  )}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}
