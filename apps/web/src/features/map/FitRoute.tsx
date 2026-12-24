import { useEffect } from "react";
import { useMap } from "react-leaflet";

/** Moves the map until the whole line is in view. */
export function FitRoute({ line, covered = 0 }: { line: [number, number][]; covered?: number }) {
  const map = useMap();
  useEffect(() => {
    map.fitBounds(line, { paddingTopLeft: [32, 32], paddingBottomRight: [32, 32 + covered], maxZoom: 16 });
  }, [line, covered, map]);
  return null;
}
