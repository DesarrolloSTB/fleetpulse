import { useMemo } from "react";
import { Marker, Polyline } from "react-leaflet";
import { BaseMap } from "../map/BaseMap";
import { cutAt, type Line } from "../map/lines";
import { ECUADOR, ShowLines, stopIcon } from "../map/ShowLines";
import { VehicleMarker } from "../map/VehicleMarker";
import { markerState } from "../map/liveMap";
import type { VehicleRow } from "../vehicles/vehicleRow";
import type { TripStep } from "./vehicleTrips";

/** A trip on the map. `id` is what the click selects: its vehicle, or the trip itself when it ended. */
export interface DrawnTrip {
  id: string;
  step: TripStep;
  color: string;
  /** Place in the list of the vehicle, for a trip that waits. */
  number?: number;
}

export interface TripsMapProps {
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

interface TripLineProps extends Pick<DrawnTrip, "color" | "number"> {
  line: Line;
  status: TripStep["trip"]["status"];
  position: Placed["position"] | null;
  quiet: boolean;
  onClick: () => void;
}

/** What the vehicle already drove is solid. What is left is clear, and a trip that waits is dotted. */
function TripLine({ line, status, position, color, number, quiet, onClick }: TripLineProps) {
  const { done, rest } = useMemo(() => {
    if (status === "ARRIVED") return { done: line, rest: [] };
    return status === "ACTIVE" && position ? cutAt(line, position) : { done: [], rest: line };
  }, [line, status, position]);
  const fade = quiet ? 0.25 : 1;
  const events = { click: onClick };
  const end = line.at(-1)!;
  return (
    <>
      <Polyline
        positions={rest}
        className={`fp-line ${color}`}
        pathOptions={{ weight: 5, opacity: (status === "PLANNED" ? 0.8 : 0.4) * fade, dashArray: status === "PLANNED" ? "2 10" : undefined }}
        eventHandlers={events}
      />
      <Polyline positions={done} className={`fp-line ${color}`} pathOptions={{ weight: 5, opacity: fade }} eventHandlers={events} />
      {!quiet && <Marker position={end} icon={stopIcon(number ?? "", color)} interactive={false} keyboard={false} zIndexOffset={-9999} />}
    </>
  );
}

// View: the trips on the map of the country, each one with the color of its vehicle (FTW-330).
export function TripsMap({ trips, lines, rows, selectedId, view, onSelect }: TripsMapProps) {
  const drawn = trips.flatMap((trip) => {
    const line = lines?.get(trip.step.trip.id);
    return line && line.length > 1 ? [{ ...trip, line }] : [];
  });
  const chosen = drawn.filter(({ id }) => id === selectedId);
  const shown = chosen.length > 0 ? chosen : drawn;
  const positionOf = (vehicleId: string) => rows.find(({ id }) => id === vehicleId)?.position ?? null;
  return (
    <section className="fp-map" aria-label="Map of the trips">
      <BaseMap center={ECUADOR} zoom={7}>
        {/* The lines of the next trips can come after the person selects the vehicle. */}
        <ShowLines lines={shown.map(({ line }) => line)} view={`${view} ${shown.length}`} />
        {drawn.map(({ id, step: { list, trip }, line, color, number }) => (
          <TripLine
            key={trip.id}
            line={line}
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
            <VehicleMarker key={row.id} row={row} state={markerState(row)} selected={false} named onSelect={onSelect} />
          ))}
      </BaseMap>
    </section>
  );
}
