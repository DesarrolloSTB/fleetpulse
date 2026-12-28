import type { Place } from "./places";
import { pageTexts } from "./texts";

/** The street, the city and the speed. */
export function Where({ place, speed, detail }: { place: Place; speed?: number; detail?: string }) {
  const second = [place.street && place.city, detail].filter(Boolean).join(" · ");
  return (
    <div className="track-place">
      <p>
        <strong>{place.street || place.city || pageTexts().onMap}</strong>
        {second && <small>{second}</small>}
      </p>
      {speed !== undefined && (
        <p className="track-speed">
          {Math.round(speed)} <small>km/h</small>
        </p>
      )}
    </div>
  );
}
