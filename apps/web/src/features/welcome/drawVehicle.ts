/** The cab of the truck in this drawing: its center and its size. The small square of the logo becomes it. */
export const CAB = { x: 21.5, size: 22 };

function box(ctx: CanvasRenderingContext2D, x: number, y: number, width: number, height: number, radius: number, fill: string) {
  ctx.beginPath();
  ctx.roundRect(x, y, width, height, radius);
  ctx.fillStyle = fill;
  ctx.fill();
}

/** A thin line around the last box: a white truck is also seen on a white street. */
function edge(ctx: CanvasRenderingContext2D) {
  ctx.strokeStyle = "#1f2b3d66";
  ctx.lineWidth = 1.2;
  ctx.stroke();
}

const GLASS = "#1f2b3d";

function cab(ctx: CanvasRenderingContext2D, x: number, width: number, color: string) {
  box(ctx, x, -11, width, 22, 7, "#fff");
  edge(ctx);
  box(ctx, x + 2, -9, width - 4, 18, 5, color);
}

/** Seen from above and looking to the right. "born" goes from only the cab to the whole truck. */
export function drawTruck(ctx: CanvasRenderingContext2D, color: string, born: number) {
  const length = 42 * born;
  if (length > 1) {
    box(ctx, 8 - length, -12, length, 24, 4, "#fff");
    edge(ctx);
    ctx.fillStyle = "#b4bfcf";
    for (const x of [-24, -14, -4]) if (x > 10 - length) ctx.fillRect(x, -8, 1.5, 16);
  }
  cab(ctx, 10, 23, color);
  box(ctx, 19, -7, 7, 14, 2.5, GLASS);
}

export function drawCar(ctx: CanvasRenderingContext2D, color: string) {
  cab(ctx, -23, 46, color);
  box(ctx, 0, -7, 7, 14, 2.5, GLASS);
  box(ctx, -17, -6.5, 5, 13, 2, GLASS);
}

/** The name of a vehicle, over it and never out of the screen. */
export function drawLabel(ctx: CanvasRenderingContext2D, text: string, x: number, y: number, width: number, [paper, ink]: readonly [string, string]) {
  ctx.font = "600 13px Inter, system-ui, sans-serif";
  const size = ctx.measureText(text).width + 22;
  const left = Math.min(width - size - 10, Math.max(10, x - size / 2));
  box(ctx, left, y, size, 28, 10, paper);
  ctx.fillStyle = ink;
  ctx.textBaseline = "middle";
  ctx.fillText(text, left + 11, y + 14.5);
}
