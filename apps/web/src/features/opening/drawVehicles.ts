/** The vehicles of the user during the flight: a point with a beat. In the live map they become their icons. */
export function drawVehicles(ctx: CanvasRenderingContext2D, spots: { x: number; y: number }[], color: string, shown: number, seconds: number) {
  const beat = (seconds / 1.4) % 1;
  ctx.fillStyle = color;
  ctx.strokeStyle = "#fff";
  ctx.lineWidth = 2.5;
  for (const { x, y } of spots) {
    ctx.globalAlpha = 0.4 * (1 - beat) * shown;
    circle(x, y, 9 + 20 * beat);
    ctx.globalAlpha = shown;
    circle(x, y, 7);
    ctx.stroke();
  }

  function circle(x: number, y: number, radius: number) {
    ctx.beginPath();
    ctx.arc(x, y, radius, 0, 2 * Math.PI);
    ctx.fill();
  }
}
