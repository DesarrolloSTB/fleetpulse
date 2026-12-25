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

const NORTH = Math.PI / 2;
/** The whole screen has map, as with "background-size: cover" of the sign-in page. */
export const coverZoom = ({ width, height }: Screen) => Math.max(width / CITY.width, height / CITY.height);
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
  const view = {
    x,
    y,
    // The scenes were drawn for a phone of 390 points. A tablet sees them bigger.
    zoom: Math.max(coverZoom(screen), scene.zoom * Math.min(1.6, screen.width / 390)),
    turn: 0,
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
