import { liveMap } from "../map/liveMap";
import { flyToMap } from "./flyToMap";
import { prepareFlight, type Flight } from "./flight";
import { askedTiles } from "./mapLevels";
import { calm } from "./motion";

/** "start": the app opens. "login": it comes from the sign-in page, with its city. "again": the page was only loaded again. */
export type OpeningKind = "start" | "login" | "again";
export type OpeningPhase = "wait" | "logo" | "flight" | "leaving";

export interface OpeningControl {
  kind: OpeningKind;
  /** The user is known and the app is behind. */
  isReady: () => boolean;
  /** The live map is what the user sees next. */
  canFly: () => boolean;
  show: (phase: OpeningPhase) => void;
  onDone: () => void;
}

/** Of openingLogo.css: until the lanes of the F are in their place after the sign-in, and until the logo is complete. */
const LANES_MILLIS = 1000;
const LOGO_MILLIS = 950;
const LEAVE_MILLIS = 400;
/** Without a map, or without vehicles in it, the opening does not wait more. */
const NO_MAP_MILLIS = 800;
const NO_VEHICLES_MILLIS = 2500;

/** Runs the opening until the app is on the screen. Returns how to stop it. */
export function playOpening(box: HTMLElement, { kind, isReady, canFly, show, onDone }: OpeningControl) {
  const plain = kind === "again" || calm();
  let lanesAt = 0;
  let readyAt = 0;
  let logoAt = plain ? 1 : 0;
  let flight: Flight | null = null;
  let timer: ReturnType<typeof setTimeout>;
  let stopFlight: (() => void) | undefined;
  // The lanes run while the app loads. At the end of each turn the F is complete.
  let resting = true;
  box.onanimationstart = box.onanimationiteration = ({ animationName, type }) => {
    if (animationName === "fp-lane") resting = type === "animationiteration";
  };
  // A touch goes at once to the app.
  box.onpointerdown = () => isReady() && onDone();
  liveMap.covered = true;

  function wait(now: number) {
    frame = requestAnimationFrame(wait);
    lanesAt ||= now + (kind === "login" ? LANES_MILLIS : 0);
    if (!isReady()) return;
    readyAt ||= now;
    const flies = !plain && canFly();
    if (!flight && flies && liveMap.current && (liveMap.placed || now - readyAt > NO_VEHICLES_MILLIS)) {
      flight = prepareFlight(liveMap.current, window.innerWidth, window.innerHeight);
      askedTiles.clear();
    }
    const loading = flight ? !flight.loaded : flies && (liveMap.current || now - readyAt < NO_MAP_MILLIS);
    // The logo does not open until the pictures of the map are ready: to prepare them stops it.
    if (loading) return;
    if (!logoAt) {
      if (!resting || now < lanesAt) return;
      show("logo");
      logoAt = now + LOGO_MILLIS;
    }
    if (now < logoAt) return;
    cancelAnimationFrame(frame);
    if (flight) stopFlight = flyToMap(box, kind, flight, onDone);
    show(stopFlight ? "flight" : "leaving");
    if (!stopFlight) timer = setTimeout(onDone, LEAVE_MILLIS);
  }
  let frame = requestAnimationFrame(wait);

  return () => {
    cancelAnimationFrame(frame);
    clearTimeout(timer);
    stopFlight?.();
    liveMap.covered = false;
  };
}
