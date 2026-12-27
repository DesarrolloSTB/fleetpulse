import { Button, StatusBadge, VehicleIcon } from "@fleetpulse/ui";
import { useLanguage } from "../shared/language";
import { lastPosition, movementText, type VehicleRow } from "./vehicleRow";

export interface VehicleRowsProps {
  rows: VehicleRow[];
  /** Only for the account admin (FTW-193, FTW-203). */
  onEdit?: (id: string) => void;
  onRestore?: (id: string) => void;
  restoringId: string | null;
}

// View: the Vehicles screen, one row for each vehicle (FTW-281). The speed shows only when the vehicle moves.
export function VehicleRows({ rows, onEdit, onRestore, restoringId }: VehicleRowsProps) {
  const [language] = useLanguage();
  return (
    <ul className="fp-people" aria-label="Vehicles">
      {rows.map((row) => (
        <li key={row.id} className="fp-vehicle-row" data-status={row.status}>
          <span className="fp-vehicle-row__icon">
            <VehicleIcon type={row.type} />
          </span>
          <span className="fp-vehicle-row__name">
            <strong>{row.plate}</strong>
            <small>
              {row.model} · {row.deviceType === "PHONE" ? "Phone as GPS" : "GPS"}
            </small>
          </span>
          <span className="fp-vehicle-row__status">
            <StatusBadge status={row.status} label={movementText(row, language)} language={language} />
          </span>
          <span className="fp-vehicle-row__now">
            {Boolean(row.kmh) && <b>{row.speed}</b>}
            <small>{lastPosition(row, language)}</small>
          </span>
          {row.pending && <span className="fp-tag fp-tag--pending">{row.pending}</span>}
          {onEdit && (
            <Button type="button" variant="secondary" aria-label={`Edit ${row.plate}`} onClick={() => onEdit(row.id)}>
              Edit
            </Button>
          )}
          {onRestore && (
            <Button
              type="button"
              variant="secondary"
              aria-label={`Restore ${row.plate}`}
              disabled={restoringId === row.id}
              onClick={() => onRestore(row.id)}
            >
              Restore
            </Button>
          )}
        </li>
      ))}
    </ul>
  );
}
