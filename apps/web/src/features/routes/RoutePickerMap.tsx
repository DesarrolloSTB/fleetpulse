import { CircleMarker, Polyline, Tooltip, useMapEvents } from "react-leaflet";
import type { Place } from "../../model/trips";
import { BaseMap } from "../map/BaseMap";
import { FitRoute } from "../map/FitRoute";
import { useTexts } from "../shared/language";
import { ROUTE_TEXTS } from "./texts";

type Line = [number, number][];
const QUITO: [number, number] = [-0.18, -78.47];

function PickPlace({ onPick }: { onPick: (lat: number, lon: number) => void }) {
  useMapEvents({
    click(event) {
      onPick(event.latlng.lat, event.latlng.lng);
    },
  });
  return null;
}

export interface RoutePickerMapProps {
  origin: Place | null;
  destination: Place | null;
  /** Calculated line, in Leaflet [lat, lon] order. */
  line: Line;
  onPick: (lat: number, lon: number) => void;
}

// View: tap the map to pick origin and destination. The points go in the pane of the markers, over the line.
export function RoutePickerMap({ origin, destination, line, onPick }: RoutePickerMapProps) {
  const t = useTexts(ROUTE_TEXTS);
  return (
    <section className="fp-map fp-history__map" aria-label={t.routeMap}>
      <BaseMap center={QUITO} zoom={12}>
        <PickPlace onPick={onPick} />
        {line.length > 1 && <FitRoute line={line} />}
        {line.length > 1 && <Polyline positions={line} weight={5} className="fp-route-line" />}
        {origin && (
          <CircleMarker center={[origin.lat, origin.lon]} radius={9} pane="markerPane" className="fp-place fp-place--origin">
            <Tooltip permanent opacity={1} direction="left" offset={[-8, 0]} className="fp-place fp-place--origin">
              {t.from}
            </Tooltip>
          </CircleMarker>
        )}
        {destination && (
          <CircleMarker center={[destination.lat, destination.lon]} radius={9} pane="markerPane" className="fp-place fp-place--destination">
            <Tooltip permanent opacity={1} direction="right" offset={[8, 0]} className="fp-place fp-place--destination">
              {t.to}
            </Tooltip>
          </CircleMarker>
        )}
      </BaseMap>
    </section>
  );
}
