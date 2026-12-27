import { useState } from "react";
import { Button, GlassPicker } from "@fleetpulse/ui";
import type { Vehicle } from "../../model/vehicle";
import { localDay } from "../map/lastWeek";
import { Dialog } from "../shared/Dialog";
import { useTexts } from "../shared/language";
import { NO_FILTERS, type AlertFilters } from "./alertList";
import { ALERT_TEXTS } from "./texts";

export interface AlertFilterBarProps {
  filters: AlertFilters;
  vehicles: Vehicle[];
  /** How many alerts these filters show. */
  count: number;
  /** On a phone, one button opens the other filters. */
  small: boolean;
  onChange: (filters: AlertFilters) => void;
}

export function AlertFilterBar({ filters, vehicles, count, small, onChange }: AlertFilterBarProps) {
  const t = useTexts(ALERT_TEXTS);
  const [choosing, setChoosing] = useState(false);
  const used = [filters.vehicleId, filters.type, filters.day].filter(Boolean).length;
  const set = (change: Partial<AlertFilters>) => onChange({ ...filters, ...change });
  const clear = used > 0 && (
    <Button type="button" variant="secondary" onClick={() => onChange({ ...NO_FILTERS, open: filters.open })}>
      {t.clear}
    </Button>
  );
  const fields = (
    <>
      <select className="fp-input" aria-label={t.vehicle} value={filters.vehicleId} onChange={({ target }) => set({ vehicleId: target.value })}>
        <option value="">{t.allVehicles}</option>
        {vehicles.map(({ id, plate }) => (
          <option key={id} value={id}>
            {plate}
          </option>
        ))}
      </select>
      <select className="fp-input" aria-label={t.type} value={filters.type} onChange={({ target }) => set({ type: target.value as AlertFilters["type"] })}>
        <option value="">{t.allTypes}</option>
        {Object.entries(t.types).map(([type, label]) => (
          <option key={type} value={type}>
            {label}
          </option>
        ))}
      </select>
      <input
        type="date"
        className="fp-input"
        aria-label={t.day}
        max={localDay.format(new Date())}
        value={filters.day}
        onChange={({ target }) => set({ day: target.value })}
      />
    </>
  );
  return (
    <div className="fp-alerts__filters">
      <GlassPicker
        label={t.filter}
        options={[
          { value: "open", label: t.onlyOpen },
          { value: "all", label: t.all },
        ]}
        value={filters.open ? "open" : "all"}
        onChange={(value) => set({ open: value === "open" })}
      />
      {small ? (
        <Button type="button" variant="secondary" aria-label={used ? t.filtersInUse(used) : undefined} onClick={() => setChoosing(true)}>
          {t.filters}
          {used > 0 && ` · ${used}`}
        </Button>
      ) : (
        <>
          {fields}
          {clear}
        </>
      )}
      {choosing && (
        <Dialog
          title={t.filters}
          onClose={() => setChoosing(false)}
          actions={
            <>
              {clear}
              <Button type="button" onClick={() => setChoosing(false)}>
                {t.showAlerts(count)}
              </Button>
            </>
          }
        >
          {fields}
        </Dialog>
      )}
    </div>
  );
}
