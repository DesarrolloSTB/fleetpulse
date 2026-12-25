import { ease, mix } from "./camera";

/** The small square of the logo on the screen: its center and its size. */
export interface Seed {
  x: number;
  y: number;
  size: number;
}
export interface Landing extends Seed {
  angle: number;
}

/** First it grows in its place, then it flies. */
export const GROW_MILLIS = 320;
export const LAND_MILLIS = GROW_MILLIS + 1000;
const BIG = 22;
const TRAIL = 5;
/** The lanes of the logo lean 12 degrees. */
const LEAN = Math.tan((12 * Math.PI) / 180);

/** The landing moves with the camera, so it is new in each frame and the square always falls on the truck. */
export function drawSeed(ctx: CanvasRenderingContext2D, from: Seed, to: Landing, millis: number, color: string) {
  const grown = 1 - (1 - Math.min(1, millis / GROW_MILLIS)) ** 3;
  const flown = Math.max(0, millis - GROW_MILLIS) / (LAND_MILLIS - GROW_MILLIS);
  const top = Math.min(from.y, to.y) - 150;
  const side = (from.x + to.x) / 2 - 30;
  for (let n = flown > 0 ? TRAIL - 1 : 0; n >= 0; n--) {
    const part = ease(Math.max(0, Math.min(1, flown - n * 0.045)));
    const rest = 1 - part;
    const size = flown > 0 ? mix(BIG, to.size, part) * (1 - n * 0.1) : mix(from.size, BIG, grown);
    ctx.save();
    ctx.globalAlpha = n === 0 ? 1 : 0.34 - n * 0.055;
    ctx.translate(rest * rest * from.x + 2 * rest * part * side + part * part * to.x, rest * rest * from.y + 2 * rest * part * top + part * part * to.y);
    ctx.rotate(to.angle * part);
    ctx.transform(1, 0, -LEAN * rest, 1, 0, 0);
    ctx.beginPath();
    ctx.roundRect(-size / 2, -size / 2, size, size, mix(1, 7, part) * (size / BIG));
    ctx.fillStyle = color;
    ctx.fill();
    ctx.restore();
  }
}
