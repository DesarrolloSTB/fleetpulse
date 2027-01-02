import type { ReactNode } from "react";
import { Loader, StatusBadge, VehicleIcon, VehicleMapState } from "@fleetpulse/ui";
import truckIcon from "../../assets/truck.svg";
import { useLanguage } from "../shared/language";
import { EmptyState, ErrorState } from "../shared/ListStates";
import type { RowAction } from "../shared/RowMenu";
import { useMinute } from "../shared/useMinute";
import { VEHICLE_TEXTS } from "./texts";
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
  /** Cards only: where a vehicle is, in place of its model (FTW-366). */
  place?: (row: VehicleRow) => ReactNode;
  /** Cards only: a line under the data of a vehicle. */
  note?: (row: VehicleRow) => ReactNode;
  /** Rows only: given to the account admin, it adds a menu to each row (FTW-193). */
  actions?: (row: VehicleRow) => RowAction[];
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
  place,
  note,
  actions,
  onRestore,
  restoringId = null,
  restoreError = null,
}: VehicleListViewProps) {
  const [language] = useLanguage();
  const t = VEHICLE_TEXTS[language];
  // A vehicle that stops reporting must not stay in "now".
  useMinute();

  if (state === "loading") {
    return <Loader label={t.loading} />;
  }
  if (state === "unauthorized") {
    return <ErrorState message={t.sessionExpired} action={t.signInAgain} onRetry={onSignIn} />;
  }
  if (state === "error") {
    return <ErrorState message={t.notLoaded} onRetry={onRetry} />;
  }
  if (state === "empty") {
    return (
      <EmptyState
        icon={truckIcon}
        title={onRestore ? t.noArchived : t.noVehicles}
        action={onAdd && { label: t.addFirst, onClick: onAdd }}
      >
        {onRestore ? t.archivedText : t.emptyText}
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
                {row.sos ? <VehicleMapState state="sos" language={language} /> : <StatusBadge status={row.status} label={movementText(row, language)} language={language} />}
              </span>
              <span className="fp-vehicle-card__line fp-vehicle-card__meta">
                {place?.(row) ?? <span>{row.model}</span>}
                <span>{lastPosition(row, language)}</span>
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
      <VehicleRows rows={rows} actions={actions} onRestore={onRestore} restoringId={restoringId} />
    </>
  );
}
