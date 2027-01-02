import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import { fetchStats } from "../../services/statsService";
import { Dialog } from "../shared/Dialog";
import { useLanguage } from "../shared/language";
import { ErrorState } from "../shared/ListStates";
import { SHARED_TEXTS } from "../shared/texts";
import { DIALOG_TEXTS } from "./dialogTexts";
import { dayName, duration, fillWeek, kilometers, lastWeek } from "./lastWeek";
import "./stats.css";

export interface StatsDialogProps {
  vehicleId: string;
  plate: string;
  accessToken: string;
  onClose: () => void;
}

// View: statistics of one vehicle (US-19, FTW-189). Each bar is a day, and its button shows the numbers of that day.
export function StatsDialog({ vehicleId, plate, accessToken, onClose }: StatsDialogProps) {
  const [language] = useLanguage();
  const t = DIALOG_TEXTS[language];
  const [days] = useState(() => lastWeek(Date.now()));
  const today = days[6]!;
  const [selected, setSelected] = useState(today);
  const stats = useQuery({
    queryKey: ["stats", vehicleId, today],
    queryFn: async () => fillWeek(days, await fetchStats(accessToken, vehicleId, days[0]!, today)),
  });
  const week = stats.data ?? [];
  const day = week.find(({ date }) => date === selected);
  const longest = Math.max(...week.map(({ distanceKm }) => distanceKm), 1);
  const total = week.reduce((sum, { distanceKm }) => sum + distanceKm, 0);

  return (
    <Dialog
      title={t.statsTitle(plate)}
      onClose={onClose}
      actions={
        <Button type="button" variant="secondary" onClick={onClose}>
          {SHARED_TEXTS[language].close}
        </Button>
      }
    >
      {stats.isPending && <Loader label={t.loadingStats} />}
      {stats.isError && <ErrorState message={t.statsNotLoaded} onRetry={() => void stats.refetch()} />}
      {day && (
        <>
          <h3 className="fp-stats__day" aria-live="polite">
            {selected === today ? t.today : dayName(selected, { weekday: "long", month: "short", day: "numeric" }, language)}
          </h3>
          <dl className="fp-vehicle-panel__facts">
            <div>
              <dt>{t.distance}</dt>
              <dd>{kilometers(day.distanceKm, language)}</dd>
            </div>
            <div>
              <dt>{t.timeMoving}</dt>
              <dd>{duration(day.movingMinutes)}</dd>
            </div>
            {day.idleMinutes != null && (
              <div>
                <dt>{t.idle}</dt>
                <dd>{duration(day.idleMinutes)}</dd>
              </div>
            )}
            <div>
              <dt>{t.topSpeed}</dt>
              <dd>{Math.round(day.maxSpeedKmh)} km/h</dd>
            </div>
            <div>
              <dt>{t.alerts}</dt>
              <dd>{day.alertCount}</dd>
            </div>
          </dl>
          <p className="fp-stats__total">{t.weekDistance}: {kilometers(total, language)}</p>
          <ul className="fp-stats__chart">
            {week.map(({ date, distanceKm }) => (
              <li key={date}>
                <button
                  type="button"
                  aria-pressed={date === selected}
                  aria-label={`${dayName(date, { weekday: "long", day: "numeric" }, language)}: ${kilometers(distanceKm, language)}`}
                  title={kilometers(distanceKm, language)}
                  onClick={() => setSelected(date)}
                >
                  <span className="fp-stats__track">
                    <span className="fp-stats__bar" style={{ height: `${(distanceKm / longest) * 100}%` }} />
                  </span>
                  {dayName(date, { weekday: "short" }, language)}
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
    </Dialog>
  );
}
