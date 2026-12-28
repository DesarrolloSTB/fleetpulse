import { useState, type ToggleEvent } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import bellIcon from "../../assets/bell.svg";
import { fetchAlertsBetween } from "../../services/alertService";
import type { Navigate } from "../../shell/menu";
import { localDay } from "../map/lastWeek";
import { barBottom } from "../map/placeCard";
import { useTexts } from "../shared/language";
import { useVehicleList } from "../vehicles/useVehicleList";
import { AlertRow } from "./AlertRow";
import { ALERT_TEXTS } from "./texts";

const SEEN = "fleetpulse-alerts-seen";

/** The alerts of today, and how many are new since the last time that it was open in this browser. */
export function AlertsBell({ accessToken, onNavigate }: { accessToken: string; onNavigate: Navigate }) {
  const t = useTexts(ALERT_TEXTS);
  const today = localDay.format(new Date());
  const alerts = useQuery({
    queryKey: ["alerts", today],
    queryFn: () => fetchAlertsBetween(accessToken, today, today),
    refetchInterval: 15_000,
  });
  const vehicles = useVehicleList(accessToken).data;
  const [seen, setSeen] = useState(() => Date.parse(localStorage.getItem(SEEN) ?? "") || 0);
  const [open, setOpen] = useState(false);
  const rows = alerts.data ?? [];
  const fresh = rows.filter(({ startedAt }) => Date.parse(startedAt) > seen).length;

  function onToggle({ newState }: ToggleEvent) {
    setOpen(newState === "open");
    const now = Date.now();
    setSeen(now);
    localStorage.setItem(SEEN, new Date(now).toISOString());
  }

  // The browser puts a popover over everything, and closes it with Escape or a touch outside.
  return (
    <>
      <button type="button" className="fp-bell" popoverTarget="alerts-of-today" aria-label={fresh ? t.todayNew(fresh) : t.today}>
        <span className="fp-icon" style={{ maskImage: `url("${bellIcon}")` }} aria-hidden="true" />
        {fresh > 0 && <span className="fp-bell__count">{fresh > 99 ? "99+" : fresh}</span>}
      </button>
      <section
        id="alerts-of-today"
        popover="auto"
        className="fp-bell-list"
        aria-label={t.today}
        onBeforeToggle={({ currentTarget }) => (currentTarget.style.top = `${barBottom() + 8}px`)}
        onToggle={onToggle}
      >
        {open && (
          <>
            <h2>{t.today}</h2>
            {rows.length === 0 ? (
              <p>{t.noneToday}</p>
            ) : (
              <ul>
                {rows.map((alert) => (
                  <AlertRow
                    key={alert.id}
                    alert={alert}
                    plate={vehicles.find(({ id }) => id === alert.vehicleId)?.plate}
                    onSelect={() => onNavigate("alerts", alert.vehicleId)}
                  />
                ))}
              </ul>
            )}
            <Button type="button" variant="secondary" onClick={() => onNavigate("alerts")}>
              {t.seeAll}
            </Button>
          </>
        )}
      </section>
    </>
  );
}
