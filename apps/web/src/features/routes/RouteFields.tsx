import { useQuery } from "@tanstack/react-query";
import type { CalculationType } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { calculateRoute } from "../../services/routeService";
import { duration } from "../map/lastWeek";
import { toLine } from "../map/lines";
import { useLanguage } from "../shared/language";
import { fallbackWarning } from "./pathType";
import { withPoint, type RouteDraft } from "./routeDraft";
import { RoutePickerMap } from "./RoutePickerMap";
import { ROUTE_TEXTS } from "./texts";

export interface RouteFieldsProps {
  accessToken: string;
  draft: RouteDraft;
  /** In a trip the vehicle already says which path it needs. */
  askType?: boolean;
  onChange: (draft: RouteDraft) => void;
}

// View: draws a route with two taps on the map. The path is calculated alone after the second one (FTW-331).
export function RouteFields({ accessToken, draft, askType = true, onChange }: RouteFieldsProps) {
  const [language] = useLanguage();
  const t = ROUTE_TEXTS[language];
  const { origin, destination, type, from, to } = draft;
  const path = useQuery({
    queryKey: ["route-path", origin, destination, type],
    queryFn: () => calculateRoute(accessToken, { origin: origin!, destination: destination!, calculationType: type }),
    enabled: origin !== null && destination !== null,
    staleTime: Infinity,
    retry: false,
  });

  let step = t.tapStart;
  if (origin && !destination) step = t.tapDestination;
  else if (path.isFetching) step = t.calculating;
  else if (path.data) step = `${path.data.distanceKm.toFixed(0)} km · ${duration(path.data.durationMin)} · ${t.paths[path.data.calculationType]}`;
  const warning = path.data && fallbackWarning(type, path.data.calculationType, language);
  return (
    <>
      <RoutePickerMap
        origin={origin}
        destination={destination}
        line={path.data ? toLine(path.data.geometry) : []}
        onPick={(lat, lon) => onChange(withPoint(draft, { lat, lon }))}
      />
      {path.isError ? (
        <p className="fp-panel__error" role="alert">{path.error instanceof ApiError && path.error.status === 422 ? t.noRoute : t.notCalculated}</p>
      ) : (
        <p role="status">{step}</p>
      )}
      {warning && <p className="fp-path-warning">{warning}</p>}
      <div className="fp-route-names">
        <label>
          {t.from}
          <input value={from} required maxLength={80} placeholder="Tulcán" onChange={(event) => onChange({ ...draft, from: event.target.value })} />
        </label>
        <label>
          {t.to}
          <input value={to} required maxLength={80} placeholder="Quito" onChange={(event) => onChange({ ...draft, to: event.target.value })} />
        </label>
      </div>
      {askType && (
        <label>
          {t.path}
          <select value={type} onChange={(event) => onChange({ ...draft, type: event.target.value as CalculationType })}>
            {(Object.keys(t.paths) as CalculationType[]).map((value) => (
              <option key={value} value={value}>
                {t.paths[value]}
              </option>
            ))}
          </select>
        </label>
      )}
    </>
  );
}
