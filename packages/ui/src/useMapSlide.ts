import { useCallback, useEffect } from "react";
import { findSlide, slide } from "./useSlide";

/** The parts of a Leaflet map that are used here: this package does not need Leaflet. */
export interface SlidingMap<Place> {
  getContainer(): HTMLElement;
  getPane(name: string): HTMLElement | undefined;
  panTo(place: Place, options: { animate: boolean }): unknown;
  panBy(offset: [number, number], options: { animate: boolean }): unknown;
}

/**
 * Moves the map under a marker of useSlide: the same time and the same steps, so the marker stays in its place on the
 * screen. Leaflet would draw the map in each frame (FTW-327). A finger on the map stops it where it is.
 */
export function useMapSlide<Place>(map: SlidingMap<Place>) {
  useEffect(() => {
    const container = map.getContainer();
    const stop = () => {
      const pane = map.getPane("mapPane");
      const sliding = pane && findSlide(pane);
      if (!sliding) return;
      const seen = pane.getBoundingClientRect();
      sliding.cancel();
      const now = pane.getBoundingClientRect();
      map.panBy([now.x - seen.x, now.y - seen.y], { animate: false });
    };
    // Before Leaflet, which starts the drag with the same event.
    container.addEventListener("pointerdown", stop, true);
    return () => container.removeEventListener("pointerdown", stop, true);
  }, [map]);

  return useCallback(
    (place: Place, duration: number) =>
      slide([map.getPane("mapPane")], duration, () => map.panTo(place, { animate: false })),
    [map],
  );
}
