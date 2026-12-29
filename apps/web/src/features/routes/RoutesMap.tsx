import { Fragment, useMemo } from "react";
import { Marker, Polyline } from "react-leaflet";
import type { SavedRoute } from "../../model/trips";
import { BaseMap } from "../map/BaseMap";
import { toLine } from "../map/lines";
import { ECUADOR, ShowLines, stopIcon } from "../map/ShowLines";
import { useTexts } from "../shared/language";
import { ROUTE_TEXTS } from "./texts";
import type { DrawnWay } from "./useRouteWays";

export interface RoutesMapProps {
  routes: SavedRoute[];
  /** The other ways of the selected route. */
  ways: DrawnWay[];
  selectedId?: string;
  onSelect: (id: string) => void;
}

// View: the routes of the list on the map; the selected one has its color and its two ends (FTW-331).
export function RoutesMap({ routes, ways, selectedId, onSelect }: RoutesMapProps) {
  const t = useTexts(ROUTE_TEXTS);
  const drawn = useMemo(() => routes.map(({ id, geometry }) => ({ id, line: toLine(geometry) })).filter(({ line }) => line.length > 1), [routes]);
  const selected = drawn.find(({ id }) => id === selectedId);
  return (
    <section className="fp-map" aria-label={t.map}>
      <BaseMap center={ECUADOR} zoom={7}>
        <ShowLines lines={selected ? [selected.line, ...ways.map(({ line }) => line)] : drawn.map(({ line }) => line)} view={selected?.id ?? drawn.map(({ id }) => id).join()} />
        {drawn.map(({ id, line }) => (
          <Polyline key={id} positions={line} weight={4} className="fp-line" pathOptions={{ opacity: selected ? 0.35 : 1 }} eventHandlers={{ click: () => onSelect(id) }} />
        ))}
        {selected && (
          <>
            {ways.map(({ id, line }, index) => (
              <Fragment key={id}>
                <Polyline positions={line} weight={4} className="fp-line fp-line--on" pathOptions={{ opacity: 0.7, dashArray: "8 8" }} />
                <Marker position={line[Math.floor(line.length / 2)]!} icon={stopIcon(index + 2)} title={t.way(index + 2)} />
              </Fragment>
            ))}
            <Polyline key={`${selected.id}-on`} positions={selected.line} weight={6} className="fp-line fp-line--on" />
            <Marker position={selected.line[0]!} icon={stopIcon("A")} title={t.start} />
            <Marker position={selected.line.at(-1)!} icon={stopIcon("B")} title={t.destination} />
          </>
        )}
      </BaseMap>
    </section>
  );
}
