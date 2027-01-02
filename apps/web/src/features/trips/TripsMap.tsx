import { Polyline } from "react-leaflet";
import { BaseMap } from "../map/BaseMap";
import type { Line } from "../map/lines";
import { ECUADOR, ShowLines } from "../map/ShowLines";
import { TripLine } from "../map/TripLine";
import { VehicleMarker } from "../map/VehicleMarker";
import { markerState } from "../map/liveMap";
import { useTexts } from "../shared/language";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { TRIP_TEXTS } from "./texts";
import type { TripStep } from "./vehicleTrips";

/** A trip on the map. `id` is what the click selects: its vehicle, or the trip itself when it ended. */
export interface DrawnTrip {
  id: string;
  step: TripStep;
  color: string;
  /** Place in the list of the vehicle, for a trip that waits. */
  number?: number;
  /** The road that it drove, when it was not the planned one (FTW-335). */
  driven?: Line;
}

export interface TripsMapProps {
  accessToken: string;
  trips: DrawnTrip[];
  lines?: Map<string, Line>;
  /** Vehicles to show, with their last position. */
  rows: VehicleRow[];
  selectedId?: string;
  /** Changes when the map has to show other trips. */
  view: string;
  onSelect: (id: string) => void;
}

type Placed = VehicleRow & { position: [number, number] };

// View: the trips on the map of the country, each one with the color of its vehicle (FTW-330).
export function TripsMap({ accessToken, trips, lines, rows, selectedId, view, onSelect }: TripsMapProps) {
  const { map } = useTexts(TRIP_TEXTS);
  const drawn = trips.flatMap((trip) => {
    const line = lines?.get(trip.step.trip.id);
    return line && line.length > 1 ? [{ ...trip, line }] : [];
  });
  const chosen = drawn.filter(({ id }) => id === selectedId);
  const shown = chosen.length > 0 ? chosen : drawn;
  const planned = chosen.filter(({ driven }) => driven);
  const positionOf = (vehicleId: string) => rows.find(({ id }) => id === vehicleId)?.position ?? null;
  return (
    <section className="fp-map" aria-label={map}>
      <BaseMap center={ECUADOR} zoom={7}>
        {/* The lines of the next trips can come after the person selects the vehicle. */}
        <ShowLines lines={shown.flatMap(({ line, driven }) => (driven ? [line, driven] : [line]))} view={`${view} ${shown.length}`} />
        {planned.map(({ id, line }) => (
          <Polyline key={`${id}-planned`} positions={line} className="fp-line" pathOptions={{ weight: 4, dashArray: "2 10" }} interactive={false} />
        ))}
        {drawn.map(({ id, step: { list, trip }, line, driven, color, number }) => (
          <TripLine
            key={trip.id}
            line={driven ?? line}
            status={trip.status}
            position={trip.status === "ACTIVE" ? positionOf(list.vehicleId) : null}
            color={color}
            number={id === selectedId ? number : undefined}
            quiet={selectedId !== undefined && id !== selectedId}
            onClick={() => onSelect(id)}
          />
        ))}
        {rows
          .filter((row): row is Placed => row.position !== null)
          .map((row) => (
            <VehicleMarker
              key={row.id}
              accessToken={accessToken}
              row={row}
              state={markerState(row)}
              selected={false}
              named
              onSelect={onSelect}
            />
          ))}
      </BaseMap>
    </section>
  );
}
