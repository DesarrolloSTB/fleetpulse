import { mix } from "../welcome/camera";
import { LOGO, type LogoPart } from "./logo";
import { partOf, soft } from "./motion";

/** The camera is through the F. */
export const DIVE_SECONDS = 1.2;
/** The point of the logo where the camera enters: the second lane. */
const DOOR = { x: 100, y: 158 };

export interface Dive {
  logo: LogoPart[];
  /** Where the logo of the page is. */
  from: DOMRect;
  width: number;
  height: number;
  /** What is around the F: the city of the sign-in, or only the color of the app. */
  drawAround: (part: number) => void;
}

/** The camera goes into the F of the logo: its lanes open like windows and the map is behind them (FTW-301). */
export function drawDive(ctx: CanvasRenderingContext2D, { logo, from, width, height, drawAround }: Dive, seconds: number) {
  const part = partOf(seconds, 0, DIVE_SECONDS);
  const start = from.height / LOGO.height;
  // The second lane covers the screen, also with its slant.
  const end = Math.max((height * 1.08) / LOGO.lane, (width + height * 0.26) / 196);
  const scale = start * (end / start) ** (part ** 2.2);
  const toMiddle = soft(partOf(seconds, 0.02, 0.62));
  const open = soft(partOf(seconds, 0.36, 0.8));
  drawAround(part);

  ctx.save();
  ctx.translate(mix(from.left + (67 + DOOR.x - 0.2126 * DOOR.y) * start, width / 2, toMiddle), mix(from.top + DOOR.y * start, height / 2, toMiddle));
  ctx.scale(scale, scale);
  ctx.transform(1, 0, -0.2126, 1, 0, 0);
  ctx.translate(-DOOR.x, -DOOR.y);
  const [lanes, letters] = [logo.slice(0, 3), logo.slice(3)];
  // The other letters go away: only the F stays.
  ctx.globalAlpha = 1 - soft(partOf(seconds, 0.05, 0.42));
  letters.forEach(fill);
  ctx.globalAlpha = open;
  ctx.globalCompositeOperation = "destination-out";
  lanes.forEach(fill);
  ctx.globalCompositeOperation = "source-over";
  ctx.globalAlpha = 1 - open;
  lanes.forEach(fill);
  ctx.globalAlpha = partOf(seconds, 0.3, 0.5) * (1 - partOf(part, 0.88, 1));
  ctx.lineWidth = Math.min(12, 3.5 / scale);
  for (const { shape, color } of lanes) {
    ctx.strokeStyle = color;
    ctx.stroke(shape);
  }
  ctx.restore();

  function fill({ shape, color }: LogoPart) {
    ctx.fillStyle = color;
    ctx.fill(shape);
  }
}
