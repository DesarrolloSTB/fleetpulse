import { useEffect, useRef, useState } from "react";
import { DomEvent } from "leaflet";
import { useMap, useMapEvent } from "react-leaflet";
import { GlassPicker, stepTime, useMapSlide } from "@fleetpulse/ui";
import { useTexts } from "../shared/language";
import type { Line } from "./lines";
import { liveMap } from "./liveMap";
import { barHeight, sheetHeight } from "./placeCard";
import { MAP_TEXTS } from "./texts";

const FOLLOW_ZOOM = 16;
/** The time to move the map when the vehicle did not move, for example when a panel opens. */
const SHORT_MS = 250;
/** Pixels at the bottom of the map under the control of this file. */
const CONTROL_HEIGHT = 76;
/** Space around the route, in pixels. On a phone the controls are at the top. */
const EDGE = 48;
const PHONE_CONTROLS = 130;

type Movement = "free" | "follow" | "route";

export interface FollowVehicleProps {
  position: [number, number];
  recordedAt?: string;
  /** Pixels at the right of the map under a panel: the vehicle goes to the middle of the rest. */
  covered: number;
  /** Planned line of its trip: with it, the map can also show all the way (FTW-333). */
  route?: Line;
}

/** Shows all the route of the selected vehicle, or keeps the vehicle in the center while it moves. Dragging the map stops it. */
export function FollowVehicle({ position: [lat, lng], recordedAt, covered, route }: FollowVehicleProps) {
  const t = useTexts(MAP_TEXTS);
  const map = useMap();
  const [chosen, setChosen] = useState<Movement>();
  // The route can arrive after the vehicle is selected, and its trip can end while the person looks at it.
  const movement = chosen && (chosen !== "route" || route) ? chosen : route ? "route" : "follow";
  const following = movement === "follow";
  const arrived = useRef(false);
  const [step] = useState(stepTime);
  const slideTo = useMapSlide(map);
  useMapEvent("dragstart", () => setChosen("free"));

  useEffect(() => {
    const passed = step([lat, lng], recordedAt);
    if (!following) return;
    // The middle of the part of the map that nothing covers.
    const offset: [number, number] = [covered / 2, ((sheetHeight() || CONTROL_HEIGHT) - barHeight(map)) / 2];
    const center = (zoom: number) => map.unproject(map.project([lat, lng], zoom).add(offset), zoom);
    if (arrived.current) {
      // The same time as the marker: the vehicle stays in its place on the screen and the map moves under it.
      slideTo(center(map.getZoom()), passed || SHORT_MS);
      return;
    }
    // A new position during the flight only moves its end.
    const zoom = Math.max(map.getZoom(), FOLLOW_ZOOM);
    if (liveMap.covered) {
      map.setView(center(zoom), zoom, { animate: false });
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
  }, [map, slideTo, following, step, lat, lng, recordedAt, covered]);

  useEffect(() => {
    if (movement !== "route" || !route) return;
    const sheet = sheetHeight();
    map.flyToBounds(route, {
      paddingTopLeft: [EDGE, barHeight(map) + (sheet ? PHONE_CONTROLS : EDGE)],
      paddingBottomRight: [covered + EDGE, sheet ? EDGE / 2 + sheet : CONTROL_HEIGHT + EDGE],
      duration: 1,
      animate: !liveMap.covered && !window.matchMedia("(prefers-reduced-motion: reduce)").matches,
    });
  }, [map, movement, route, covered]);

  function change(next: Movement) {
    arrived.current = false;
    setChosen(next);
  }

  return (
    // Without this, a drag of the glass also drags the map.
    <div className="fp-map__follow" ref={(element) => void (element && DomEvent.disableClickPropagation(element))}>
      <GlassPicker
        label={t.movement}
        options={[
          { value: "free", label: t.free },
          { value: "follow", label: t.follow },
          ...(route ? [{ value: "route" as const, label: t.trip }] : []),
        ]}
        value={movement}
        onChange={change}
      />
    </div>
  );
}
