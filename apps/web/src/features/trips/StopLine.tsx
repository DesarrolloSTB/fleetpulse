import type { Vehicle } from "../../model/vehicle";
import { placeLabel } from "../shared/format";
import { VehicleIcon } from "../vehicles/VehicleIcon";
import type { TripStop } from "./tripStops";

export const STATES: Record<TripStop["state"], string> = {
  arrived: "Arrived",
  active: "On the way",
  planned: "Planned",
  canceled: "Canceled",
};

export const VehicleBadge = ({ type }: { type: Vehicle["type"] }) => (
  <span className="fp-stop__vehicle" aria-hidden="true">
    <VehicleIcon type={type} />
  </span>
);

/** Stops joined by a line, dotted between two routes. trips.css draws it from left to right, or down on a phone. */
export function StopLine({ stops, vehicleType = "TRUCK" }: { stops: TripStop[]; vehicleType?: Vehicle["type"] }) {
  return (
    <ol className="fp-stops">
      {stops.map((stop, index) => {
        const to = stops[index + 1];
        return (
          <li key={stop.id} className="fp-stop" data-state={stop.state} aria-current={stop.vehicle ? "step" : undefined}>
            <span className="fp-stop__dot">{stop.vehicle === "waiting" && <VehicleBadge type={vehicleType} />}</span>
            {to && (
              <span className={`fp-stop__way${to.free ? " fp-stop__way--free" : ""}`} data-state={to.state}>
                {to.vehicle === "moving" && <VehicleBadge type={vehicleType} />}
              </span>
            )}
            <span className="fp-stop__name">{placeLabel(stop.place)}</span>
            {stop.state === "canceled" ? (
              <small className="fp-stop__canceled">Canceled</small>
            ) : (
              stop.route && <span className="fp-sr-only">{STATES[stop.state]}</span>
            )}
            {stop.starts && <small>Route {stop.starts} starts here</small>}
            {stop.route?.customerName && <small>{stop.route.customerName}</small>}
            {stop.route?.arrivedFar && <small className="fp-stop__far">Far from the destination</small>}
          </li>
        );
      })}
    </ol>
  );
}
