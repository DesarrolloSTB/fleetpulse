import { useEffect, useRef, useState } from "react";
import { DomEvent } from "leaflet";
import { useMap, useMapEvent } from "react-leaflet";
import { GlassPicker } from "@fleetpulse/ui";
import { liveMap } from "./liveMap";
import { barBottom } from "./placeCard";

const FOLLOW_ZOOM = 16;
/** Pixels at the bottom of the map under the control of this file. */
const CONTROL_HEIGHT = 76;

export interface FollowVehicleProps {
  position: [number, number];
  /** Pixels at the right of the map under a panel: the vehicle goes to the middle of the rest. */
  covered: number;
}

/** Flies to the selected vehicle and keeps it in the center while it moves. Dragging the map stops it. */
export function FollowVehicle({ position: [lat, lng], covered }: FollowVehicleProps) {
  const map = useMap();
  const [following, setFollowing] = useState(true);
  const arrived = useRef(false);
  useMapEvent("dragstart", () => setFollowing(false));

  // On a phone the list is below the map: bring the map back into view.
  useEffect(() => {
    void map.getContainer().scrollIntoView({ block: "nearest", behavior: "smooth" });
  }, [map]);

  useEffect(() => {
    if (!following) return;
    // The middle of the part of the map that nothing covers.
    const offset: [number, number] = [covered / 2, (CONTROL_HEIGHT - barBottom()) / 2];
    const center = (zoom: number) => map.unproject(map.project([lat, lng], zoom).add(offset), zoom);
    if (arrived.current) {
      map.panTo(center(map.getZoom()));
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
  }, [map, following, lat, lng, covered]);

  function change(movement: string) {
    arrived.current = false;
    setFollowing(movement === "follow");
  }

  return (
    // Without this, a drag of the glass also drags the map.
    <div className="fp-map__follow" ref={(element) => void (element && DomEvent.disableClickPropagation(element))}>
      <GlassPicker
        label="Map movement"
        options={[
          { value: "free", label: "Free map" },
          { value: "follow", label: "Follow" },
        ]}
        value={following ? "follow" : "free"}
        onChange={change}
      />
    </div>
  );
}
