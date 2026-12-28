import { useEffect, useRef } from "react";
import { divIcon } from "leaflet";
import { useMap } from "react-leaflet";
import { usePhone } from "@fleetpulse/ui";
import type { Line } from "./lines";
import { showPlaces } from "./showPlaces";

/** The center of the country, for a map that has nothing to show yet. */
export const ECUADOR: [number, number] = [-1.4, -78.6];

/** A number or a letter in a circle. Only fixed values: no user text in this HTML. */
export const stopIcon = (text: string | number, color = "") =>
  divIcon({ className: `fp-stop-pin ${color}`, html: String(text), iconSize: [24, 24] });

/** Shows every line of a new view. The first time the map does not fly. */
export function ShowLines({ lines, view }: { lines: Line[]; view: string }) {
  const map = useMap();
  const small = usePhone();
  const shown = useRef("");
  const points = lines.flat();
  useEffect(() => {
    function show() {
      const { y } = map.getSize();
      // A window that opens has no size yet: the map says when it has it.
      if (shown.current === view || points.length === 0 || y === 0) return;
      const animate = shown.current !== "";
      shown.current = view;
      showPlaces(map, points, { small, below: small ? y / 2 : 0, maxZoom: 14, animate });
    }
    show();
    map.on("resize", show);
    return () => void map.off("resize", show);
  }, [map, points, view, small]);
  return null;
}
