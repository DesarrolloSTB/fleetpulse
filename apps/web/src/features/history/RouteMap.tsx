import { useEffect } from "react";
import { CircleMarker, Polyline, Tooltip, useMap } from "react-leaflet";
import type { Position } from "../../services/historyService";
import { BaseMap } from "../map/BaseMap";

type Line = [number, number][];

function FitRoute({ line }: { line: Line }) {
  const map = useMap();
  useEffect(() => {
    map.fitBounds(line, { padding: [32, 32], maxZoom: 16 });
  }, [line, map]);
  return null;
}

// View: the line of the day, its ends and the current point of the player.
export function RouteMap({ line, point }: { line: Line; point: Position }) {
  return (
    <section className="fp-map fp-history__map" aria-label="Route map">
      <BaseMap center={line[0]!} zoom={12}>
        <FitRoute line={line} />
        <Polyline positions={line} className="fp-history__line" />
        <CircleMarker center={line[0]!} radius={6} className="fp-history__line">
          <Tooltip permanent direction="left">Start</Tooltip>
        </CircleMarker>
        <CircleMarker center={line[line.length - 1]!} radius={6} className="fp-history__line">
          <Tooltip permanent direction="right">End</Tooltip>
        </CircleMarker>
        <CircleMarker center={[point.lat, point.lon]} radius={8} className="fp-marker fp-marker--normal" />
      </BaseMap>
    </section>
  );
}
