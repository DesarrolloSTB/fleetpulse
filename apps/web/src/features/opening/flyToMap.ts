import { liveMap } from "../map/liveMap";
import { mapColors } from "../map/PaintedTiles";
import { COVER, ease, viewOf } from "../welcome/camera";
import { cityMaps, paint, themeOf } from "../welcome/paint";
import { DIVE_SECONDS, drawDive } from "./dive";
import { drawVehicles } from "./drawVehicles";
import { prepareMenus, type MenuGroup } from "./enterMenus";
import type { Flight } from "./flight";
import { logoOf } from "./logo";
import { partOf, soft } from "./motion";
import type { OpeningKind } from "./playOpening";

/** Seconds. The menus enter when the camera does not move any more to the eye; with the last group the map of the flight goes away. */
const LAND = 2.6;
const PREPARE = 1.65;
const ENTER: readonly [MenuGroup, number][] = [["bars", LAND - 0.2], ["panels", LAND + 0.05], ["rest", LAND + 0.35]];
const END = LAND + 1.1;

/** The camera goes through the F of the logo and falls to the live map. Returns how to stop it. */
export function flyToMap(box: HTMLElement, kind: OpeningKind, flight: Flight, onDone: () => void) {
  const [map, front] = Array.from(box.querySelectorAll("canvas")) as [HTMLCanvasElement, HTMLCanvasElement];
  const [ctx, over] = [map.getContext("2d"), front.getContext("2d")];
  // The user can go back to another page before the flight or during it.
  if (!ctx || !over || !liveMap.current) return;
  const [width, height] = [window.innerWidth, window.innerHeight];
  const sharp = Math.min(2, window.devicePixelRatio || 1);
  // The pictures of the map have one point per pixel, as in the live map.
  Object.assign(map, { width, height });
  Object.assign(front, { width: width * sharp, height: height * sharp });
  const container = liveMap.current.getContainer();
  // Safari does not have filters in a canvas: there mapLevels.ts cannot give the pictures their colors.
  if (!("filter" in ctx)) map.style.filter = mapColors();
  const style = getComputedStyle(box);
  const land = style.backgroundColor;
  const [tint, vehicle] = ["--tint", "--vehicle"].map((name) => style.getPropertyValue(name)) as [string, string];
  const mark = box.querySelector(".fp-wordmark")!;
  const screen = { width, height, middle: height / 2 };
  const cover = viewOf(COVER, screen);
  const dive = {
    logo: logoOf(mark),
    from: mark.getBoundingClientRect(),
    width,
    height,
    drawAround(part: number) {
      if (kind === "login") {
        const view = { ...cover, zoom: cover.zoom * (1 + 0.5 * part ** 2) };
        return paint(over, cityMaps(), themeOf(), COVER, screen, { view, parts: [], shown: 1, time: 0 }, {});
      }
      over.fillStyle = land;
      over.fillRect(0, 0, width, height);
    },
  };
  const waiting = [...ENTER];
  // The first drawing of each picture is slow. It is done while the logo is still, behind the front canvas.
  const slow = [...flight.news];
  let menus: ReturnType<typeof prepareMenus> | undefined;
  let start = 0;

  function draw(now: number) {
    if (!liveMap.current) return onDone();
    frame = requestAnimationFrame(draw);
    if (slow.length > 0) return flight.draw(ctx!, slow.pop()!);
    start ||= now;
    const seconds = (now - start) / 1000;
    if (waiting.length > 0) drawMap(seconds);
    if (seconds > PREPARE) menus ??= prepareMenus(document.querySelector<HTMLElement>(".fp-app")!, container.getBoundingClientRect());
    if (waiting[0] && seconds > waiting[0][1]) menus!.play(waiting.shift()![0]);
    // The live map is exactly as the last picture.
    box.hidden = waiting.length === 0;
    if (seconds > END) onDone();
  }

  function drawMap(seconds: number) {
    const part = ease(partOf(seconds, 0.1, LAND));
    flight.draw(ctx!, part);
    over!.setTransform(sharp, 0, 0, sharp, 0, 0);
    over!.clearRect(0, 0, width, height);
    over!.globalAlpha = 1;
    if (seconds < DIVE_SECONDS) drawDive(over!, dive, seconds);
    // The blue of the app over the map, until the camera arrives.
    over!.globalAlpha = 0.42 * (1 - soft(partOf(seconds, LAND - 1, LAND - 0.15)));
    over!.globalCompositeOperation = "destination-over";
    over!.fillStyle = tint;
    over!.fillRect(0, 0, width, height);
    over!.globalCompositeOperation = "source-over";
    drawVehicles(over!, flight.vehiclesAt(part), vehicle, soft(partOf(seconds, DIVE_SECONDS, DIVE_SECONDS + 0.35)), seconds);
  }

  drawMap(0);
  let frame = requestAnimationFrame(draw);
  return () => {
    cancelAnimationFrame(frame);
    menus?.stop();
  };
}
