import { useState } from "react";
import { Button, Loader } from "@fleetpulse/ui";
import historyIcon from "../../assets/history.svg";
import truckIcon from "../../assets/truck.svg";
import type { Me } from "../../model/user";
import { TopBar } from "../../shell/TopBar";
import { ApiError } from "../../services/apiClient";
import { useTexts } from "../shared/language";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { DaySummary } from "./DaySummary";
import { DownloadDialog } from "./DownloadDialog";
import { RoutePlayer } from "./RoutePlayer";
import { HISTORY_TEXTS } from "./texts";
import { useHistory } from "./useHistory";

export interface HistoryPageProps {
  token: string;
  me: Me;
  /** The vehicle of the panel that opened the page, if any. */
  initial?: string;
  /** The day of the alert that opened the page, if any. */
  initialDay?: string;
}

// View: route of one vehicle in one day (Figma "Web · 10 Route history", US-07).
export function HistoryPage({ token, me, initial, initialDay }: HistoryPageProps) {
  const { vehicles, route, vehicle, setSelected, day, setDay, min, max } = useHistory(token, me.plan, initial, initialDay);
  const [downloading, setDownloading] = useState(false);
  const t = useTexts(HISTORY_TEXTS);
  const error = vehicles.error ?? route.error;

  let content;
  if (error) {
    const outsidePlan = error instanceof ApiError && error.code === "HISTORY_OUTSIDE_PLAN";
    content = <ErrorState message={outsidePlan ? t.outsidePlan : t.notLoaded} onRetry={() => void (vehicles.error ? vehicles : route).refetch()} />;
  } else if (vehicles.isPending) content = <Loader label={t.loadingVehicles} />;
  else if (!vehicle)
    content = (
      <EmptyState icon={truckIcon} title={t.noVehicles}>
        {t.noVehiclesText}
      </EmptyState>
    );
  // The server is not asked for these days, so there is no answer to wait for.
  else if (day < min || day > max)
    content = (
      <EmptyState icon={historyIcon} title={t.outsidePlan} action={{ label: t.seeToday, onClick: () => setDay(max) }}>
        {t.outsidePlanText}
      </EmptyState>
    );
  else if (!route.data) content = <Loader label={t.loadingRoute} />;
  else if (route.data.points.length === 0)
    content = (
      <EmptyState icon={historyIcon} title={t.noPositions}>
        {t.noPositionsText}
      </EmptyState>
    );
  else
    content = (
      <div className="fp-history__day">
        <DaySummary token={token} vehicle={vehicle} day={day} points={route.data.points} />
        <RoutePlayer key={vehicle + day} {...route.data} />
      </div>
    );

  return (
    <>
      <TopBar title={t.title} />
      <div className="fp-content fp-history">
        <div className="fp-history__filters">
          <label>
            {t.vehicle}
            <select className="fp-input" value={vehicle} onChange={(event) => setSelected(event.target.value)}>
              {vehicles.data?.map(({ id, plate }) => (
                <option key={id} value={id}>
                  {plate}
                </option>
              ))}
            </select>
          </label>
          <label>
            {t.day}
            <input
              className="fp-input"
              type="date"
              value={day}
              min={min}
              max={max}
              onChange={({ target }) => {
                if (target.value >= min && target.value <= max) setDay(target.value);
              }}
            />
          </label>
          {vehicle && (
            <Button type="button" variant="secondary" onClick={() => setDownloading(true)}>
              {t.downloadExcel}
            </Button>
          )}
        </div>
        {content}
        {downloading && vehicles.data && (
          <DownloadDialog
            token={token}
            vehicles={vehicles.data}
            me={me}
            min={min}
            max={max}
            onClose={() => setDownloading(false)}
          />
        )}
      </div>
    </>
  );
}
