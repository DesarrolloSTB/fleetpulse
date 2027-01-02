import { Button, StatusBadge, VehicleIcon } from "@fleetpulse/ui";
import { SHELL_TEXTS } from "../../shell/texts";
import { useLanguage } from "../shared/language";
import { RowMenu, type RowAction } from "../shared/RowMenu";
import { VEHICLE_TEXTS } from "./texts";
import { lastPosition, movementText, type VehicleRow } from "./vehicleRow";

export interface VehicleRowsProps {
  rows: VehicleRow[];
  /** Only for the account admin (FTW-193, FTW-203). */
  actions?: (row: VehicleRow) => RowAction[];
  onRestore?: (id: string) => void;
  restoringId: string | null;
}

// View: the Vehicles screen, one row for each vehicle (FTW-281). The speed shows only when the vehicle moves.
export function VehicleRows({ rows, actions, onRestore, restoringId }: VehicleRowsProps) {
  const [language] = useLanguage();
  const t = VEHICLE_TEXTS[language];
  return (
    <ul className="fp-people" aria-label={SHELL_TEXTS[language].vehicles}>
      {rows.map((row) => (
        <li key={row.id} className="fp-vehicle-row" data-status={row.status}>
          <span className="fp-vehicle-row__icon">
            <VehicleIcon type={row.type} />
          </span>
          <span className="fp-vehicle-row__name">
            <strong>{row.plate}</strong>
            <small>
              {row.model} · {row.deviceType === "PHONE" ? t.phoneAsGps : "GPS"}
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
          {actions && <RowMenu label={t.more(row.plate)} actions={actions(row)} />}
          {onRestore && (
            <Button
              type="button"
              variant="secondary"
              aria-label={`${t.restore} ${row.plate}`}
              disabled={restoringId === row.id}
              onClick={() => onRestore(row.id)}
            >
              {t.restore}
            </Button>
          )}
        </li>
      ))}
    </ul>
  );
}
