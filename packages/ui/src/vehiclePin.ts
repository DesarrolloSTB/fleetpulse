import { vehicleIconClass, type VehicleType } from "./VehicleIcon";
import { MAP_STATES, type MapState } from "./VehicleMapState";

/**
 * The options of a Leaflet divIcon: this package does not need Leaflet. Color, symbol and silhouette, so the state is
 * never shown by color alone (NFR-05). Only fixed values: no user text in this HTML.
 */
export function vehiclePin(type: VehicleType, state: MapState, selected = false) {
  const symbol = MAP_STATES.find((entry) => entry.state === state)?.icon ?? "";
  return {
    className: "fp-pin-anchor",
    html: `<span class="fp-pin fp-pin--${state}${selected ? " fp-pin--selected" : ""}"><span class="${vehicleIconClass(type)}"></span><span class="fp-pin__state">${symbol}</span></span>`,
    iconSize: [40, 40] as [number, number],
  };
}
