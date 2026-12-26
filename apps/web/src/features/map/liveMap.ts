import type { Map } from "leaflet";
import type { MapState } from "@fleetpulse/ui";
import type { VehicleRow } from "../vehicles/vehicleRow";

/** What the opening knows of the live map to fly to it (FTW-301). */
export const liveMap = {
  current: null as Map | null,
  /** Its vehicles are in view. */
  placed: false,
  /** The opening is over it: a movement of the map would not be seen. */
  covered: false,
};

/** The state of the marker of a vehicle, the same in every map. */
export const markerState = ({ sos, status }: VehicleRow): MapState =>
  sos ? "sos" : status === "online" ? "normal" : status === "parked" || status === "stopped" ? status : "no-signal";
