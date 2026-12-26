import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import { fetchStats } from "../../services/statsService";
import { Dialog } from "../shared/Dialog";
import { ErrorState } from "../shared/ListStates";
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
      title={`Statistics ${plate}`}
      onClose={onClose}
      actions={
        <Button type="button" variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      {stats.isPending && <Loader label="Loading statistics…" />}
      {stats.isError && <ErrorState message="Could not load the statistics." onRetry={() => void stats.refetch()} />}
      {day && (
        <>
          <h3 className="fp-stats__day" aria-live="polite">
            {selected === today ? "Today" : dayName(selected, { weekday: "long", month: "short", day: "numeric" })}
          </h3>
          <dl className="fp-vehicle-panel__facts">
            <div>
              <dt>Distance</dt>
              <dd>{kilometers(day.distanceKm)}</dd>
            </div>
            <div>
              <dt>Time moving</dt>
              <dd>{duration(day.movingMinutes)}</dd>
            </div>
            <div>
              <dt>Top speed</dt>
              <dd>{Math.round(day.maxSpeedKmh)} km/h</dd>
            </div>
            <div>
              <dt>Alerts</dt>
              <dd>{day.alertCount}</dd>
            </div>
          </dl>
          <p className="fp-stats__total">Distance of the last 7 days: {kilometers(total)}</p>
          <ul className="fp-stats__chart">
            {week.map(({ date, distanceKm }) => (
              <li key={date}>
                <button
                  type="button"
                  aria-pressed={date === selected}
                  aria-label={`${dayName(date, { weekday: "long", day: "numeric" })}: ${kilometers(distanceKm)}`}
                  title={kilometers(distanceKm)}
                  onClick={() => setSelected(date)}
                >
                  <span className="fp-stats__track">
                    <span className="fp-stats__bar" style={{ height: `${(distanceKm / longest) * 100}%` }} />
                  </span>
                  {dayName(date, { weekday: "short" })}
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
    </Dialog>
  );
}
