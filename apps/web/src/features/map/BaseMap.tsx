import "leaflet/dist/leaflet.css";
import { useEffect, type ReactNode } from "react";
import { MapContainer, TileLayer, useMap } from "react-leaflet";
import { liquidGlass } from "@fleetpulse/ui";
import { PaintedTiles } from "./PaintedTiles";

export const TILES = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
const CREDIT = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors';
const FIREFOX = globalThis.CSS?.supports?.("-moz-appearance", "none") ?? false;
const Tiles = FIREFOX ? PaintedTiles : TileLayer;

/** Leaflet only hears the window: tell it when a side panel changes the size of the map. */
function KeepSize() {
  const map = useMap();
  useEffect(() => {
    const observer = new ResizeObserver(() => map.invalidateSize());
    observer.observe(map.getContainer());
    return () => observer.disconnect();
  }, [map]);
  return null;
}

/** The zoom buttons belong to Leaflet: give them the glass by hand. */
function GlassZoom() {
  const map = useMap();
  useEffect(() => {
    const zoom = map.zoomControl.getContainer();
    zoom?.classList.add("fp-glass");
    return liquidGlass(zoom ?? null);
  }, [map]);
  return null;
}

/** The map of every screen. "tapHold" gives a long press to Android too, not only to an iPhone. app.css gives the tiles the colors of the theme (FTW-236). */
export function BaseMap({ center, zoom, children }: { center: [number, number]; zoom: number; children: ReactNode }) {
  return (
    <MapContainer center={center} zoom={zoom} className="fp-map__canvas" tapHold>
      <Tiles attribution={CREDIT} url={TILES} />
      <KeepSize />
      <GlassZoom />
      {children}
    </MapContainer>
  );
}
