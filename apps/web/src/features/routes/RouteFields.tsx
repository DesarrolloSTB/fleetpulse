import { useQuery } from "@tanstack/react-query";
import type { CalculationType } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { calculateRoute } from "../../services/routeService";
import { duration } from "../map/lastWeek";
import { toLine } from "../map/lines";
import { fallbackWarning, PATH_LABELS } from "./pathType";
import { withPoint, type RouteDraft } from "./routeDraft";
import { RoutePickerMap } from "./RoutePickerMap";

export interface RouteFieldsProps {
  accessToken: string;
  draft: RouteDraft;
  /** In a trip the vehicle already says which path it needs. */
  askType?: boolean;
  onChange: (draft: RouteDraft) => void;
}

const calculationError = (error: unknown) =>
  error instanceof ApiError && error.status === 422
    ? "There is no route between these places."
    : "Could not calculate the route. Try again.";

// View: draws a route with two taps on the map. The path is calculated alone after the second one (FTW-331).
export function RouteFields({ accessToken, draft, askType = true, onChange }: RouteFieldsProps) {
  const { origin, destination, type, from, to } = draft;
  const path = useQuery({
    queryKey: ["route-path", origin, destination, type],
    queryFn: () => calculateRoute(accessToken, { origin: origin!, destination: destination!, calculationType: type }),
    enabled: origin !== null && destination !== null,
    staleTime: Infinity,
    retry: false,
  });

  let step = "Tap the start on the map.";
  if (origin && !destination) step = "Now tap the destination.";
  else if (path.isFetching) step = "Calculating the route…";
  else if (path.data) step = `${path.data.distanceKm.toFixed(0)} km · ${duration(path.data.durationMin)} · ${PATH_LABELS[path.data.calculationType]}`;
  const warning = path.data && fallbackWarning(type, path.data.calculationType);
  return (
    <>
      <RoutePickerMap
        origin={origin}
        destination={destination}
        line={path.data ? toLine(path.data.geometry) : []}
        onPick={(lat, lon) => onChange(withPoint(draft, { lat, lon }))}
      />
      {path.isError ? (
        <p className="fp-panel__error" role="alert">{calculationError(path.error)}</p>
      ) : (
        <p role="status">{step}</p>
      )}
      {warning && <p className="fp-path-warning">{warning}</p>}
      <div className="fp-route-names">
        <label>
          From
          <input value={from} required maxLength={80} placeholder="Tulcán" onChange={(event) => onChange({ ...draft, from: event.target.value })} />
        </label>
        <label>
          To
          <input value={to} required maxLength={80} placeholder="Quito" onChange={(event) => onChange({ ...draft, to: event.target.value })} />
        </label>
      </div>
      {askType && (
        <label>
          Path
          <select value={type} onChange={(event) => onChange({ ...draft, type: event.target.value as CalculationType })}>
            {(Object.keys(PATH_LABELS) as CalculationType[]).map((value) => (
              <option key={value} value={value}>
                {PATH_LABELS[value]}
              </option>
            ))}
          </select>
        </label>
      )}
    </>
  );
}
