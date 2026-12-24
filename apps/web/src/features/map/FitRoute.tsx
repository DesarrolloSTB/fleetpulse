import { useEffect } from "react";
import { useMap } from "react-leaflet";

/** Moves the map until the whole line is in view. */
export function FitRoute({ line }: { line: [number, number][] }) {
  const map = useMap();
  useEffect(() => {
    map.fitBounds(line, { padding: [32, 32], maxZoom: 16 });
  }, [line, map]);
  return null;
}
