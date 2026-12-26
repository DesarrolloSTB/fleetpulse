import { CITY, spotOn, type RouteName } from "./city";

export interface Vehicle {
  route: RouteName;
  /** Part of the route, from 0 to 1. With "to" the vehicle keeps driving after the camera arrives. */
  at: number;
  to?: number;
  color?: "live" | "calm" | "alert";
  /** A name, or the word for a role. */
  label?: string;
  car?: boolean;
}

export interface Scene {
  /** Where the camera looks. Without it, at the first vehicle. */
  center?: readonly [number, number];
  zoom: number;
  /** The street goes up on the screen, as in a navigator. */
  drive?: boolean;
  lines?: readonly RouteName[];
  /** How many stops of the trip are done. */
  stops?: number;
  dim?: number;
  night?: boolean;
  vehicles?: readonly Vehicle[];
}

export interface View {
  x: number;
  y: number;
  zoom: number;
  turn: number;
  /** Height of the screen where the center of the camera is. */
  middle: number;
  dim: number;
  night: number;
}

export interface Screen {
  width: number;
  height: number;
  middle: number;
}

/** The camera looks at the middle of the map that the text leaves free. */
export const middleOver = (copy: HTMLElement | null, height: number) => (80 + (copy?.offsetTop ?? height)) / 2;

const NORTH = Math.PI / 2;
/** The avenues of the city lean 38 degrees. Behind the logo and the sign-in they are straight (FTW-301). */
const LEAN = (38 * Math.PI) / 180;

/** The least zoom without empty corners. opening.css and the sign-in page have the same numbers. */
export function coverZoom({ width, height }: Screen, turn = 0) {
  const [cos, sin] = [Math.cos(turn), Math.sin(turn)];
  return Math.max((width * cos + height * sin) / CITY.width, (width * sin + height * cos) / CITY.height);
}
/** The map as it is behind the logo and the sign-in. */
export const COVER: Scene = { center: [CITY.width / 2, CITY.height / 2], zoom: 0, dim: 1 };

export const mix = (from: number, to: number, part: number) => from + (to - from) * part;
export const ease = (part: number) => (part < 0.5 ? 4 * part ** 3 : 1 - (-2 * part + 2) ** 3 / 2);

/** Follows a vehicle: it is always in the middle and its street goes up. */
export function follow(view: View, vehicle: Vehicle, part: number): View {
  const { x, y, angle } = spotOn(vehicle.route, part);
  return { ...view, x, y, turn: -angle - NORTH };
}

export function viewOf(scene: Scene, screen: Screen): View {
  const first = scene.vehicles?.[0];
  const spot = first ? spotOn(first.route, first.to ?? first.at) : { x: 0, y: 0 };
  const [x, y] = scene.center ?? [spot.x, spot.y];
  const cover = scene === COVER;
  const turn = cover ? LEAN : 0;
  const view = {
    x,
    y,
    // The scenes were drawn for a phone of 390 points. A tablet sees them bigger.
    zoom: Math.max(coverZoom(screen, turn), scene.zoom * Math.min(1.6, screen.width / 390)),
    turn,
    middle: cover ? screen.height / 2 : screen.middle,
    dim: scene.dim ?? 0,
    night: scene.night ? 1 : 0,
  };
  return scene.drive && first ? follow(view, first, first.at) : view;
}

export function between(from: View, to: View, part: number): View {
  // The short way around: never more than half a turn.
  const turn = Math.atan2(Math.sin(to.turn - from.turn), Math.cos(to.turn - from.turn));
  return {
    x: mix(from.x, to.x, part),
    y: mix(from.y, to.y, part),
    zoom: mix(from.zoom, to.zoom, part),
    turn: from.turn + turn * part,
    middle: mix(from.middle, to.middle, part),
    dim: mix(from.dim, to.dim, part),
    night: mix(from.night, to.night, part),
  };
}

/** A point of the map on the screen. */
export function onScreen(view: View, screen: Screen, x: number, y: number) {
  const [dx, dy] = [(x - view.x) * view.zoom, (y - view.y) * view.zoom];
  const [cos, sin] = [Math.cos(view.turn), Math.sin(view.turn)];
  return { x: screen.width / 2 + dx * cos - dy * sin, y: view.middle + dx * sin + dy * cos };
}
