import "leaflet/dist/leaflet.css";
import { useEffect } from "react";
import { CircleMarker, MapContainer, Polyline, TileLayer, Tooltip, useMap } from "react-leaflet";
import type { Position } from "../../services/historyService";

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
      <MapContainer center={line[0]} zoom={12} className="fp-map__canvas">
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
          url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
        <FitRoute line={line} />
        <Polyline positions={line} className="fp-history__line" />
        <CircleMarker center={line[0]!} radius={6} className="fp-history__line">
          <Tooltip permanent direction="left">Start</Tooltip>
        </CircleMarker>
        <CircleMarker center={line[line.length - 1]!} radius={6} className="fp-history__line">
          <Tooltip permanent direction="right">End</Tooltip>
        </CircleMarker>
        <CircleMarker center={[point.lat, point.lon]} radius={8} className="fp-marker fp-marker--normal" />
      </MapContainer>
    </section>
  );
}
