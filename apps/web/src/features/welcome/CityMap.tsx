import { useEffect, useRef, useState, type RefObject } from "react";
import darkMap from "../../assets/city-dark.webp";
import lightMap from "../../assets/city-light.webp";
import { between, COVER, ease, follow, mix, onScreen, viewOf, type Scene, type Screen, type View } from "./camera";
import { spotOn } from "./city";
import { drawSeed, LAND_MILLIS, type Seed } from "./drawSeed";
import { CAB } from "./drawVehicle";
import { savedLanguage } from "./memory";
import { paint, SEED_COLOR, type Theme } from "./paint";
import { WORDS } from "./texts";

const MOVE_MILLIS = 1500;
const DRIVE_MILLIS = 5200;
const BIRTH_MILLIS = 550;

export interface CityMapProps {
  scene: Scene;
  /** The text and the buttons: the center of the camera is over them. */
  copy: RefObject<HTMLElement | null>;
  /** The square of the logo flies from here to the first vehicle. */
  seed?: Seed | null;
  onLand?: () => void;
}

function load(source: string) {
  const image = new Image();
  image.src = source;
  return image;
}

const theme = (): Theme => (document.documentElement.dataset.theme === "dark" ? "dark" : "light");

/** The city and its vehicles, on one canvas: a phone draws it faster than many moving elements. */
export function CityMap({ scene, copy, seed = null, onLand }: CityMapProps) {
  const canvas = useRef<HTMLCanvasElement>(null);
  const [maps] = useState(() => ({ dark: load(darkMap), light: load(lightMap) }));
  const last = useRef<{ view: View; parts: number[] }>(null);
  const land = useRef(onLand);
  useEffect(() => {
    land.current = onLand;
  });

  useEffect(() => {
    const element = canvas.current!;
    const ctx = element.getContext("2d", { alpha: false });
    if (!ctx) return;
    const image = maps[theme()];
    const calm = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const sharp = Math.min(2.5, window.devicePixelRatio || 1);
    const vehicles = scene.vehicles ?? [];
    const from = last.current;
    const begin = performance.now();
    let landed = !seed;
    let frame = 0;

    function draw(now: number) {
      frame = requestAnimationFrame(draw);
      const { clientWidth: width, clientHeight: height } = element;
      if (!image.complete || !width) return;
      if (element.width !== Math.round(width * sharp) || element.height !== Math.round(height * sharp)) {
        element.width = Math.round(width * sharp);
        element.height = Math.round(height * sharp);
      }
      const screen: Screen = { width, height, middle: (80 + (copy.current?.offsetTop ?? height)) / 2 };
      const millis = calm ? Infinity : now - begin;
      const part = ease(Math.min(1, millis / MOVE_MILLIS));
      const start = from?.view ?? viewOf(COVER, screen);
      const wait = seed ? LAND_MILLIS : 0;
      const parts = vehicles.map(({ at, to }, n) =>
        to === undefined ? mix(from?.parts[n] ?? at, at, part) : mix(at, to, Math.min(1, Math.max(0, millis - wait) / DRIVE_MILLIS)));
      let view = between(start, viewOf(scene, screen), part);
      if (scene.drive && vehicles[0] && from && Math.abs(start.dim) < 0.01) view = follow(view, vehicles[0], parts[0]!);
      last.current = { view, parts };

      const born = seed ? 1 - (1 - Math.min(1, Math.max(0, millis - LAND_MILLIS) / BIRTH_MILLIS)) ** 3 : 1;
      ctx!.setTransform(sharp, 0, 0, sharp, 0, 0);
      paint(ctx!, maps, theme(), scene, screen, { view, parts, shown: Math.min(1, millis / 600), born, time: calm ? 0 : now / 1000 }, WORDS[savedLanguage()]);
      if (!landed && seed && vehicles[0]) {
        const { x, y, angle } = spotOn(vehicles[0].route, parts[0]!);
        const spot = onScreen(view, screen, x + CAB.x * Math.cos(angle), y + CAB.x * Math.sin(angle));
        if (millis < LAND_MILLIS) drawSeed(ctx!, seed, { ...spot, size: CAB.size * view.zoom, angle: angle + view.turn }, millis, SEED_COLOR[theme()]);
        else {
          landed = true;
          land.current?.();
        }
      }
      // Without movement one drawing is enough.
      if (calm) cancelAnimationFrame(frame);
    }
    frame = requestAnimationFrame(draw);
    const redraw = () => draw(performance.now());
    if (calm) {
      image.addEventListener("load", redraw);
      window.addEventListener("resize", redraw);
    }
    return () => {
      cancelAnimationFrame(frame);
      image.removeEventListener("load", redraw);
      window.removeEventListener("resize", redraw);
    };
  }, [scene, seed, copy, maps]);

  return <canvas ref={canvas} className="fp-welcome__map" aria-hidden="true" />;
}
