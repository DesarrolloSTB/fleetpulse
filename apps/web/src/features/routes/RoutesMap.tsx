import { useMemo } from "react";
import { Marker, Polyline } from "react-leaflet";
import type { SavedRoute } from "../../model/trips";
import { BaseMap } from "../map/BaseMap";
import { toLine } from "../map/lines";
import { ECUADOR, ShowLines, stopIcon } from "../map/ShowLines";

export interface RoutesMapProps {
  routes: SavedRoute[];
  selectedId?: string;
  onSelect: (id: string) => void;
}

// View: every saved route on the map; the selected one has its color and its two ends (FTW-331).
export function RoutesMap({ routes, selectedId, onSelect }: RoutesMapProps) {
  const drawn = useMemo(() => routes.map(({ id, geometry }) => ({ id, line: toLine(geometry) })).filter(({ line }) => line.length > 1), [routes]);
  const selected = drawn.find(({ id }) => id === selectedId);
  return (
    <section className="fp-map" aria-label="Map of the saved routes">
      <BaseMap center={ECUADOR} zoom={7}>
        <ShowLines lines={selected ? [selected.line] : drawn.map(({ line }) => line)} view={selected?.id ?? "all"} />
        {drawn.map(({ id, line }) => (
          <Polyline key={id} positions={line} weight={4} className="fp-line" pathOptions={{ opacity: selected ? 0.35 : 1 }} eventHandlers={{ click: () => onSelect(id) }} />
        ))}
        {selected && (
          <>
            <Polyline key={`${selected.id}-on`} positions={selected.line} weight={6} className="fp-line fp-line--on" />
            <Marker position={selected.line[0]!} icon={stopIcon("A")} title="Start" />
            <Marker position={selected.line.at(-1)!} icon={stopIcon("B")} title="Destination" />
          </>
        )}
      </BaseMap>
    </section>
  );
}
