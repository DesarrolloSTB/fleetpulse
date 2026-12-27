import type { Track } from "./useTrack";

// core-api decides the status (FTW-195); this page only shows it.
const SIGNAL = {
  ONLINE: { state: "normal", badge: "online", label: "Live", reports: true },
  PARKED: { state: "parked", badge: "parked", label: undefined, reports: true },
  TRACKING_STOPPED: { state: "stopped", badge: "stopped", label: undefined, reports: false },
  NO_SIGNAL: { state: "no-signal", badge: "offline", label: undefined, reports: false },
} as const;

/** How the page shows the signal of the vehicle; a state that it does not know is "No signal". */
export const signalOf = (live: Track["live"]) =>
  live?.status && Object.hasOwn(SIGNAL, live.status) ? SIGNAL[live.status] : SIGNAL.NO_SIGNAL;
