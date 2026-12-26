import { mix } from "./camera";
import { drawTruck } from "./drawVehicle";
import { lean, LOGO, type LogoPart } from "../opening/logo";
import { partOf, soft } from "../opening/motion";
import type { Screen } from "./camera";

/** Seconds: the city appears when the logo is complete, and then the camera can go. */
export const CITY_SECONDS = [2.26, 3.06] as const;
export const LOGO_SECONDS = 3.6;
const GONE_SECONDS = LOGO_SECONDS + 0.3;

const quart = (part: number) => (part < 0.5 ? 8 * part ** 4 : 1 - (-2 * part + 2) ** 4 / 2);
/** Top, width and slant of the end of each lane. */
const LANES = [[0, 306, 22], [114, 212, 22], [228, 88, 0]] as const;

/** Where the truck of a lane is, in units of the logo. */
function truckAt(seconds: number, lane: number) {
  const time = Math.max(0, seconds - 0.2 - lane * 0.075);
  return -390 + time * 640 + time ** 3 * 1000;
}

/** The first time (FTW-301): three trucks lay the three lanes of the logo, and its letters appear behind them. */
export function drawLogo(ctx: CanvasRenderingContext2D, logo: LogoPart[], { width, height }: Screen, seconds: number, truck: string) {
  if (seconds > GONE_SECONDS) return;
  if (seconds < 0.5) leaveIcon();
  const far = quart(partOf(seconds, 0.91, 2.46));
  const [close, small] = [height / 1180, 32 / LOGO.height];
  const scale = close * (small / close) ** far;
  // From the lanes, very close, to the middle of the complete logo.
  const middle = mix(210, LOGO.width / 2, (1 / scale - 1 / close) / (1 / small - 1 / close));
  ctx.save();
  ctx.globalAlpha = 1 - soft(partOf(seconds, LOGO_SECONDS, GONE_SECONDS));
  ctx.translate(width / 2, height / 2);
  ctx.scale(scale, scale);
  ctx.translate(-middle, -LOGO.height / 2);
  lean(ctx);
  LANES.forEach(([top, length, slant], n) => {
    // The road arrives with the truck, and then its start comes from the left.
    const tail = mix(-2600, 0, quart(partOf(seconds, 0.86 + n * 0.1, 1.86 + n * 0.1)));
    const end = Math.max(tail + 4, Math.min(truckAt(seconds, n) - 60, length));
    ctx.fillStyle = logo[n]!.color;
    ctx.beginPath();
    ctx.moveTo(tail, top);
    ctx.lineTo(end, top);
    ctx.lineTo(end - slant, top + LOGO.lane);
    ctx.lineTo(tail, top + LOGO.lane);
    ctx.fill();
  });
  ctx.save();
  ctx.beginPath();
  ctx.rect(300, -10, Math.max(0, Math.min(...LANES.map((_, n) => truckAt(seconds, n))) - 420), 340);
  ctx.clip();
  ctx.fillStyle = logo[3]!.color;
  ctx.fill(logo[3]!.shape);
  ctx.restore();
  LANES.forEach(([top], n) => {
    const x = truckAt(seconds, n);
    if (x > 6000) return;
    ctx.save();
    ctx.translate(x, top + LOGO.lane / 2);
    ctx.transform(1, 0, 0.2126, 1, 0, 0);
    ctx.scale(2.7, 2.7);
    drawTruck(ctx, truck);
    ctx.restore();
  });
  ctx.restore();

  /** The F that Android left in the middle of the screen drives away. */
  function leaveIcon() {
    ctx.save();
    ctx.translate(width / 2 - 50.2, height / 2 - 42.5);
    ctx.scale(85 / LOGO.height, 85 / LOGO.height);
    lean(ctx);
    logo.slice(0, 3).forEach(({ shape, color }, n) => {
      ctx.save();
      ctx.translate(1500 * partOf(seconds, 0.02 + n * 0.05, 0.36 + n * 0.05) ** 2, 0);
      ctx.fillStyle = color;
      ctx.fill(shape);
      ctx.restore();
    });
    ctx.restore();
  }
}
