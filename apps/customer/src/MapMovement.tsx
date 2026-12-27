import { useEffect, useRef, useState } from "react";
import { DomEvent, type Map } from "leaflet";
import { useMap, useMapEvent } from "react-leaflet";
import { GlassPicker, stepTime, useMapSlide, type Line } from "@fleetpulse/ui";
import { pageTexts } from "./texts";

const FOLLOW_ZOOM = 15;
/** The time to move the map when the vehicle did not move, for example when the page changes its size. */
const SHORT_MS = 250;
/** Space around the route, the height of its pins, and pixels of the map under the buttons. */
const EDGE = 32;
const PIN = 48;
const BUTTONS = 76;

type Movement = "trip" | "follow" | "free";

/** Pixels of the map that the card and the buttons cover. */
function covered(map: Map) {
  const box = map.getContainer().getBoundingClientRect();
  const sheet = document.querySelector(".fp-sheet__panel")?.getBoundingClientRect();
  const band = document.querySelector(".track-sos")?.clientHeight ?? 0;
  if (sheet) return { left: 0, top: BUTTONS + band, bottom: Math.min(box.bottom - sheet.top, box.height * 0.45) };
  const card = document.querySelector(".track-card")?.getBoundingClientRect();
  return { left: (card?.right ?? box.left) - box.left, top: band, bottom: BUTTONS };
}

export interface MapMovementProps {
  at?: [number, number];
  recordedAt?: string;
  route: Line;
  /** The vehicle is close to the destination: the map gets closer too. */
  near: boolean;
}

/** Shows the whole trip, or keeps the vehicle in the middle while it moves. Dragging the map stops it. */
export function MapMovement({ at, recordedAt, route, near }: MapMovementProps) {
  const map = useMap();
  const [chosen, setChosen] = useState<Movement>();
  const all: Movement = route.length > 1 ? "trip" : "follow";
  // Without the vehicle there is nothing to follow, and a private link can stay without a trip.
  const movement = chosen === "free" || (chosen === "follow" && at) ? chosen : all;
  const opened = useRef(false);
  const arrived = useRef(false);
  const last = useRef(at);
  const [step] = useState(stepTime);
  const slideTo = useMapSlide(map);
  useMapEvent("dragstart", () => setChosen("free"));

  const [lat, lng] = at ?? [];
  useEffect(() => {
    if (lat === undefined || lng === undefined) return;
    last.current = [lat, lng];
    const passed = step([lat, lng], recordedAt);
    if (movement !== "follow") return;
    const { left, top, bottom } = covered(map);
    const center = (zoom: number) => map.unproject(map.project([lat, lng], zoom).add([-left / 2, (bottom - top) / 2]), zoom);
    if (arrived.current) {
      // The same time as the vehicle: it stays in its place on the screen and the map moves under it.
      slideTo(center(map.getZoom()), passed || SHORT_MS);
      return;
    }
    const zoom = Math.max(map.getZoom(), FOLLOW_ZOOM);
    if (!opened.current) {
      map.setView(center(zoom), zoom, { animate: false });
      opened.current = true;
      arrived.current = true;
      return;
    }
    map.flyTo(center(zoom), zoom, { duration: 1.2 });
    const land = () => {
      arrived.current = true;
    };
    map.once("zoomend", land);
    return () => {
      map.off("zoomend", land);
    };
  }, [map, slideTo, movement, step, lat, lng, recordedAt]);

  useEffect(() => {
    if (movement !== "trip") return;
    const { left, top, bottom } = covered(map);
    map.flyToBounds(near && last.current ? [last.current, route.at(-1)!] : route, {
      paddingTopLeft: [left + EDGE, top + PIN],
      paddingBottomRight: [EDGE, bottom + EDGE],
      maxZoom: FOLLOW_ZOOM + 1,
      duration: 1,
      animate: opened.current && !matchMedia("(prefers-reduced-motion: reduce)").matches,
    });
    opened.current = true;
  }, [map, movement, route, near]);

  if (!at) return null;
  const t = pageTexts();
  return (
    // Without this, a drag of the glass also drags the map.
    <div className="track-movement" ref={(element) => void (element && DomEvent.disableClickPropagation(element))}>
      <GlassPicker<Movement>
        label={t.movement}
        options={[
          ...(all === "trip" ? [{ value: "trip" as const, label: t.trip }] : []),
          { value: "follow", label: t.follow },
          { value: "free", label: t.free },
        ]}
        value={movement}
        onChange={(next) => {
          arrived.current = false;
          setChosen(next);
        }}
      />
    </div>
  );
}
