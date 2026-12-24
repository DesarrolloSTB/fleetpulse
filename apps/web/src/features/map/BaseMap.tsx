import "leaflet/dist/leaflet.css";
import { useEffect, type ReactNode } from "react";
import { MapContainer, TileLayer, useMap } from "react-leaflet";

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

/** The map of every screen. app.css gives the tiles the colors of the theme (FTW-236). */
export function BaseMap({ center, zoom, children }: { center: [number, number]; zoom: number; children: ReactNode }) {
  return (
    <MapContainer center={center} zoom={zoom} className="fp-map__canvas">
      <TileLayer
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
      />
      <KeepSize />
      {children}
    </MapContainer>
  );
}
