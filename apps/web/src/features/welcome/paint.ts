import { CITY, doneOf, ROUTES, spotOn, type RouteName } from "./city";
import { onScreen, type Scene, type Screen, type View } from "./camera";
import { drawCar, drawLabel, drawTruck } from "./drawVehicle";

const INK = {
  dark: { land: "#1f2b3d", dots: "#b4bfcf", live: "#3fb0aa", calm: "#6a8bc8", alert: "#e2665e", shade: "16, 24, 38", label: ["#26344aee", "#f3f5f8"] },
  light: { land: "#e3ebf7", dots: "#5d6d87", live: "#1f8f89", calm: "#3b62ad", alert: "#c65a54", shade: "227, 235, 247", label: ["#ffffffee", "#1e2633"] },
} as const;
export type Theme = keyof typeof INK;
export const SEED_COLOR = { dark: INK.dark.live, light: INK.light.live };

/** What changes in each frame, besides the camera. */
export interface Frame {
  view: View;
  /** Where each vehicle of the scene is on its route. */
  parts: readonly number[];
  /** 0 when a vehicle or a line appears, 1 when it is there. */
  shown: number;
  /** 0 before the square of the logo lands on the first truck, 1 when the truck is complete. */
  born: number;
  /** Seconds, for the pulse of the vehicles. */
  time: number;
}

const STOPS = [0.19, 0.31, 0.43, 0.56, 1];

function stroke(ctx: CanvasRenderingContext2D, points: readonly (readonly [number, number])[], color: string, width: number) {
  ctx.beginPath();
  for (const [x, y] of points) ctx.lineTo(x, y);
  ctx.strokeStyle = color;
  ctx.lineWidth = width;
  ctx.stroke();
}

export function paint(ctx: CanvasRenderingContext2D, maps: Record<Theme, CanvasImageSource>, theme: Theme, scene: Scene, screen: Screen, frame: Frame, words: Record<string, string>) {
  const { view, parts, shown, born, time } = frame;
  const { width, height } = screen;
  const ink = INK[theme];
  const vehicles = scene.vehicles ?? [];
  ctx.fillStyle = ink.land;
  ctx.fillRect(0, 0, width, height);
  ctx.save();
  ctx.translate(width / 2, view.middle);
  ctx.rotate(view.turn);
  ctx.scale(view.zoom, view.zoom);
  ctx.translate(-view.x, -view.y);
  ctx.drawImage(maps[theme], 0, 0, CITY.width, CITY.height);
  if (theme === "light" && view.night > 0) {
    ctx.globalAlpha = view.night;
    ctx.drawImage(maps.dark, 0, 0, CITY.width, CITY.height);
  }

  ctx.globalAlpha = shown;
  ctx.lineCap = "round";
  ctx.lineJoin = "round";
  for (const name of scene.lines ?? []) line(name);
  if (scene.stops !== undefined) STOPS.forEach((part, n) => stop(part, n < scene.stops!));
  vehicles.forEach((vehicle, n) => {
    const color = ink[vehicle.color ?? "live"];
    const alive = n === 0 ? born : 1;
    if (alive === 0) return;
    const { x, y, angle } = spotOn(vehicle.route, parts[n]!);
    ctx.save();
    ctx.translate(x, y);
    ctx.rotate(angle);
    const beat = (time / 2) % 1;
    ctx.globalAlpha = shown * 0.45 * (1 - beat);
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.arc(0, 0, 24 + 34 * beat, 0, 2 * Math.PI);
    ctx.fill();
    ctx.globalAlpha = shown;
    if (vehicle.car) drawCar(ctx, color);
    else drawTruck(ctx, color, alive);
    ctx.restore();
  });
  ctx.restore();

  if (view.night > 0) shade(34, 150, view.night, "4, 7, 14");
  ctx.globalAlpha = shown;
  vehicles.forEach(({ route, label }, n) => {
    if (!label) return;
    const { x, y } = spotOn(route, parts[n]!);
    const spot = onScreen(view, screen, x, y);
    drawLabel(ctx, words[label] ?? label, spot.x, spot.y - 34 - 30 * Math.min(1.2, view.zoom), width, ink.label);
  });
  ctx.globalAlpha = 1;
  if (view.dim > 0) shade(0, Math.max(width, height) * 0.75, view.dim, ink.shade, 0.62);

  function line(name: RouteName) {
    const color = name === "detour" ? ink.alert : ink.live;
    // Nobody planned the detour: it has no dots.
    if (name !== "detour") {
      ctx.setLineDash([1, 13]);
      stroke(ctx, ROUTES[name].points, ink.dots, 6);
      ctx.setLineDash([]);
    }
    const n = vehicles.findIndex((vehicle) => vehicle.route === name);
    if (n >= 0) stroke(ctx, doneOf(name, parts[n]!), color, 9);
  }

  function stop(part: number, done: boolean) {
    const { x, y } = spotOn("trip", part);
    ctx.beginPath();
    ctx.arc(x, y, 9, 0, 2 * Math.PI);
    ctx.fillStyle = done ? ink.live : ink.land;
    ctx.strokeStyle = "#fff";
    ctx.lineWidth = 5;
    ctx.stroke();
    ctx.fill();
  }

  /** Darker away from the center of the camera. */
  function shade(inner: number, outer: number, amount: number, color: string, start = 0) {
    const light = ctx.createRadialGradient(width / 2, view.middle, inner, width / 2, view.middle, outer);
    light.addColorStop(0, `rgba(${color}, ${start * amount})`);
    light.addColorStop(1, `rgba(${color}, ${0.93 * amount})`);
    ctx.fillStyle = light;
    ctx.fillRect(0, 0, width, height);
  }
}
