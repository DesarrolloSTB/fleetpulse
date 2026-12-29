import type { Marker as Pin } from "leaflet";
import { divIcon } from "leaflet";
import { Marker, Polyline, useMapEvents } from "react-leaflet";
import { liquidGlass, routePin } from "@fleetpulse/ui";
import { BaseMap } from "../map/BaseMap";
import type { Line } from "../map/lines";
import { ECUADOR, ShowLines } from "../map/ShowLines";
import { useTexts } from "../shared/language";
import { PLAN_TEXTS } from "./planTexts";
import type { End, Point, RoutePlace } from "./routeDraft";
import { ROUTE_TEXTS } from "./texts";

const ENDS = ["origin", "destination"] as const;

const ICONS = { origin: divIcon(routePin("A")), destination: divIcon(routePin("B")) };

function PickPlace({ onPick }: { onPick: (place: Point) => void }) {
  useMapEvents({ click: ({ latlng }) => onPick({ lat: latlng.lat, lon: latlng.lng }) });
  return null;
}

export interface RoutePlanMapProps {
  origin: RoutePlace | null;
  destination: RoutePlace | null;
  /** The path between them, in the [lat, lon] order of Leaflet. */
  line: Line;
  /** Where the vehicle is: the map opens there. */
  near?: [number, number] | null;
  /** What to do now, or how long the path is. It floats over the map, so the card of a phone does not hide it. */
  hint?: string;
  /** Without these two the route only shows. */
  onPick?: (place: Point) => void;
  onMove?: (end: End, place: Point) => void;
}

/** What the map has to show: the whole path, its two ends, the place that came from the search, or the vehicle. */
function viewOf({ origin, destination, line, near }: RoutePlanMapProps): { lines: Line[]; view: string } {
  if (line.length > 1) return { lines: [line], view: `path ${line[0]} ${line.at(-1)} ${line.length}` };
  // With the two ends the map waits for the path there, and does not go to the last place first.
  const all = !!origin && !!destination;
  const places = [origin, destination].filter((place) => all || place?.found).map((place): [number, number] => [place!.lat, place!.lon]);
  if (places.length > 0) return { lines: [places], view: `found ${places}` };
  return { lines: near && !origin && !destination ? [[near]] : [], view: `near ${near}` };
}

// View: a map that fills the window. A tap sets an end, and the finger or the mouse can move it later (FTW-342).
export function RoutePlanMap(props: RoutePlanMapProps) {
  const { line, hint, onPick, onMove } = props;
  const { start, destination } = useTexts(ROUTE_TEXTS);
  return (
    <section className="fp-map" aria-label={useTexts(PLAN_TEXTS).map}>
      <BaseMap center={ECUADOR} zoom={7}>
        {onPick && <PickPlace onPick={onPick} />}
        <ShowLines {...viewOf(props)} />
        {line.length > 1 && <Polyline positions={line} weight={6} className="fp-line fp-line--on" interactive={false} />}
        {ENDS.map((end) => {
          const place = props[end];
          return (
            place && (
              <Marker
                key={end}
                position={[place.lat, place.lon]}
                icon={ICONS[end]}
                title={end === "origin" ? start : destination}
                draggable={!!onMove}
                eventHandlers={{
                  dragend: ({ target }) => {
                    const { lat, lng } = (target as Pin).getLatLng();
                    onMove?.(end, { lat, lon: lng });
                  },
                }}
              />
            )
          );
        })}
      </BaseMap>
      {hint && (
        <p key={hint} className="fp-map__hint fp-glass" ref={liquidGlass} role="status">
          {hint}
        </p>
      )}
    </section>
  );
}
