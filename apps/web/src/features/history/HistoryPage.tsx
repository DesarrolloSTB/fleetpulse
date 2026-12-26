import { useState } from "react";
import { Button, Loader } from "@fleetpulse/ui";
import type { Me } from "../../model/user";
import { TopBar } from "../../shell/TopBar";
import { ApiError } from "../../services/apiClient";
import { DownloadDialog } from "./DownloadDialog";
import { RoutePlayer } from "./RoutePlayer";
import { useHistory } from "./useHistory";

export interface HistoryPageProps {
  token: string;
  plan: Me["plan"];
  /** The vehicle of the panel that opened the page, if any. */
  initial?: string;
  /** The day of the alert that opened the page, if any. */
  initialDay?: string;
}

const OUTSIDE_PLAN = "This data is no longer available";
const errorText = (error: Error) =>
  error instanceof ApiError && error.code === "HISTORY_OUTSIDE_PLAN" ? OUTSIDE_PLAN : "Could not load the route history";

// View: route of one vehicle in one day (Figma "Web · 10 Route history", US-07).
export function HistoryPage({ token, plan, initial, initialDay }: HistoryPageProps) {
  const { vehicles, route, vehicle, setSelected, day, setDay, min, max } = useHistory(token, plan, initial, initialDay);
  const [downloading, setDownloading] = useState(false);
  const error = vehicles.error ?? route.error;

  let content;
  if (error) {
    content = (
      <div className="fp-state" role="alert">
        <p>{errorText(error)}</p>
        <Button type="button" onClick={() => void (vehicles.error ? vehicles : route).refetch()}>
          Try again
        </Button>
      </div>
    );
  } else if (vehicles.isPending) content = <Loader label="Loading vehicles…" />;
  else if (!vehicle) content = <p role="status">No vehicles available</p>;
  // The server is not asked for these days, so there is no answer to wait for.
  else if (day < min || day > max) content = <p role="status">{OUTSIDE_PLAN}</p>;
  else if (!route.data) content = <Loader label="Loading route…" />;
  else if (route.data.points.length === 0) content = <p role="status">No positions for this day</p>;
  else content = <RoutePlayer key={vehicle + day} {...route.data} />;

  return (
    <>
      <TopBar title="Route history" />
      <div className="fp-content fp-history">
        <div className="fp-history__filters">
          <label>
            Vehicle
            <select className="fp-input" value={vehicle} onChange={(event) => setSelected(event.target.value)}>
              {vehicles.data?.map(({ id, plate }) => (
                <option key={id} value={id}>
                  {plate}
                </option>
              ))}
            </select>
          </label>
          <label>
            Day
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
              Download Excel
            </Button>
          )}
        </div>
        {content}
        {downloading && vehicles.data && (
          <DownloadDialog
            token={token}
            vehicles={vehicles.data}
            hasTrips={plan !== "PERSONAL"}
            min={min}
            max={max}
            onClose={() => setDownloading(false)}
          />
        )}
      </div>
    </>
  );
}
