import { VehicleMapState, type MapState } from "@fleetpulse/ui";
import { VehicleIcon } from "../vehicles/VehicleIcon";
import type { VehicleRow } from "../vehicles/vehicleRow";

/** What the map shows with the pointer over a vehicle. */
export function VehicleCard({ row, state }: { row: VehicleRow; state: MapState }) {
  return (
    <span className="fp-marker__card">
      <span className="fp-marker__head">
        <VehicleIcon type={row.type} />
        <span>
          <strong>{row.plate}</strong>
          <small>{row.model}</small>
        </span>
      </span>
      <VehicleMapState state={state} />
      <span className="fp-marker__fact">
        Speed <b>{row.speed}</b>
      </span>
      {row.stoppedAt && (
        <span className="fp-marker__fact">
          Stopped <b>{row.stoppedAt}</b>
        </span>
      )}
      <span className="fp-marker__fact">
        Last position <b>{row.lastPosition}</b>
      </span>
    </span>
  );
}
