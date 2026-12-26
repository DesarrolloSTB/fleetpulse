import { TileLayer, type Coords, type DoneCallback } from "leaflet";
import { useEffect } from "react";
import { useMap } from "react-leaflet";

/** The colors of the map in the current theme, from app.css. */
export const mapColors = () => getComputedStyle(document.documentElement).getPropertyValue("--fp-map-colors").trim();

/** Tiles that already have the colors of the theme. */
class Painted extends TileLayer {
  override createTile(coords: Coords, done: DoneCallback) {
    const tile = document.createElement("canvas");
    const image = new Image();
    image.onload = () => {
      Object.assign(tile, { width: image.width, height: image.height });
      const context = tile.getContext("2d")!;
      context.filter = mapColors();
      context.drawImage(image, 0, 0);
      done(undefined, tile);
    };
    image.onerror = () => done(new Error("No tile"), tile);
    image.src = this.getTileUrl(coords);
    return tile;
  }
}

/** For Firefox: it calculates a CSS filter again in each frame, and on a phone the map moved at 29 frames per second (FTW-301). */
export function PaintedTiles({ url, attribution }: { url: string; attribution: string }) {
  const map = useMap();
  useEffect(() => {
    const layer = new Painted(url, { attribution }).addTo(map);
    const themes = new MutationObserver(() => layer.redraw());
    themes.observe(document.documentElement, { attributeFilter: ["data-theme"] });
    return () => {
      themes.disconnect();
      layer.remove();
    };
  }, [map, url, attribution]);
  return null;
}
