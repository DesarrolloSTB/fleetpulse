import { useEffect, useRef, useState } from "react";
import { useMap, useMapEvent } from "react-leaflet";
import { liquidGlass } from "../../glass/liquidGlass";

const FOLLOW_ZOOM = 16;

export interface FollowVehicleProps {
  plate: string;
  position: [number, number];
}

/** Flies to the selected vehicle and keeps it in the center while it moves. Dragging the map stops it. */
export function FollowVehicle({ plate, position: [lat, lng] }: FollowVehicleProps) {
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
    if (arrived.current) {
      map.panTo([lat, lng]);
      return;
    }
    // A new position during the flight only moves its end.
    map.flyTo([lat, lng], Math.max(map.getZoom(), FOLLOW_ZOOM), { duration: 1.2 });
    const land = () => {
      arrived.current = true;
    };
    map.once("zoomend", land);
    return () => {
      map.off("zoomend", land);
    };
  }, [map, following, lat, lng]);

  function toggle() {
    arrived.current = false;
    setFollowing(!following);
  }

  return (
    <button type="button" className="fp-map__follow fp-glass" ref={liquidGlass} aria-pressed={following} onClick={toggle}>
      {following ? `Following ${plate}` : `Follow ${plate}`}
    </button>
  );
}
