import type { ReactNode } from "react";
import { Loader, StatusBadge, VehicleMapState } from "@fleetpulse/ui";
import truckIcon from "../../assets/truck.svg";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { useMinute } from "../shared/useMinute";
import { VehicleIcon } from "./VehicleIcon";
import { VehicleRows } from "./VehicleRows";
import type { VehicleListState } from "./useVehicleList";
import { lastPosition, movementText, type VehicleRow } from "./vehicleRow";

export interface VehicleListViewProps {
  /** "cards" for the side panel of the live map, "rows" for the Vehicles screen (Figma screens 4 and 11). */
  variant: "cards" | "rows";
  state: VehicleListState;
  rows: VehicleRow[];
  onRetry: () => void;
  onSignIn: () => void;
  /** Cards only: the vehicle whose panel is open, and what to do when a card is picked. */
  selectedId?: string | null;
  onSelect?: (id: string) => void;
  /** Given to the account admin, who can add the first vehicle. */
  onAdd?: () => void;
  /** Cards only: a line under the data of a vehicle. */
  note?: (row: VehicleRow) => ReactNode;
  /** Rows only: given to the account admin, it adds an Edit button to each row (FTW-193). */
  onEdit?: (id: string) => void;
  /** Rows only: given to the account admin when viewing archived vehicles (FTW-203). */
  onRestore?: (id: string) => void;
  restoringId?: string | null;
  restoreError?: string | null;
}

// View: only draws the state it receives from useVehicleList.
export function VehicleListView({
  variant,
  state,
  rows,
  onRetry,
  onSignIn,
  selectedId = null,
  onSelect,
  onAdd,
  note,
  onEdit,
  onRestore,
  restoringId = null,
  restoreError = null,
}: VehicleListViewProps) {
  // A vehicle that stops reporting must not stay in "now".
  useMinute();

  if (state === "loading") {
    return <Loader label="Loading vehicles…" />;
  }
  if (state === "unauthorized") {
    return <ErrorState message="Your session expired." action="Sign in again" onRetry={onSignIn} />;
  }
  if (state === "error") {
    return <ErrorState message="Could not load the vehicles." onRetry={onRetry} />;
  }
  if (state === "empty") {
    return (
      <EmptyState
        icon={truckIcon}
        title={onRestore ? "No archived vehicles." : "No vehicles yet."}
        action={onAdd && { label: "Add your first vehicle", onClick: onAdd }}
      >
        {onRestore
          ? "The vehicles that you archive appear here, and you can restore them."
          : "Your vehicles appear here and on the map as soon as their GPS sends a position."}
      </EmptyState>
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
                {row.sos ? <VehicleMapState state="sos" /> : <StatusBadge status={row.status} label={movementText(row)} />}
              </span>
              <span className="fp-vehicle-card__line fp-vehicle-card__meta">
                <span title={row.model}>
                  {row.speed} · {row.model}
                </span>
                <span>{lastPosition(row)}</span>
              </span>
              {note?.(row)}
            </button>
          </li>
        ))}
      </ul>
    );
  }

  return (
    <>
      {restoreError && (
        <p className="fp-panel__error" role="alert">
          {restoreError}
        </p>
      )}
      <VehicleRows rows={rows} onEdit={onEdit} onRestore={onRestore} restoringId={restoringId} />
    </>
  );
}
