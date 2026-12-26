import type { Map } from "leaflet";

/** What the opening knows of the live map to fly to it (FTW-301). */
export const liveMap = {
  current: null as Map | null,
  /** Its vehicles are in view. */
  placed: false,
  /** The opening is over it: a movement of the map would not be seen. */
  covered: false,
};
