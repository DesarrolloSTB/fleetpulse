import { useEffect, useRef, type RefObject } from "react";
import { calm, partOf, soft } from "../opening/motion";
import { logoOf, type LogoPart } from "../opening/logo";
import { between, COVER, ease, follow, middleOver, mix, viewOf, type Scene, type Screen, type View } from "./camera";
import { CITY_SECONDS, drawLogo } from "./drawLogo";
import { savedLanguage } from "../shared/language";
import { cityMaps, inkOf, paint, themeOf } from "./paint";
import { WORDS } from "./texts";

const MOVE_MILLIS = 1500;
const DRIVE_MILLIS = 5200;

export interface CityMapProps {
  scene: Scene;
  /** The text and the buttons: the center of the camera is over them. */
  copy: RefObject<HTMLElement | null>;
  /** First, three trucks build this logo of the page. */
  logo?: RefObject<Element | null>;
}

/** The city and its vehicles, on one canvas: a phone draws it faster than many moving elements. */
export function CityMap({ scene, copy, logo }: CityMapProps) {
  const canvas = useRef<HTMLCanvasElement>(null);
  const last = useRef<{ view: View; parts: number[] }>(null);
  const building = useRef<{ parts: LogoPart[]; begin: number }>(null);

  useEffect(() => {
    const element = canvas.current!;
    const ctx = element.getContext("2d");
    if (!ctx) return;
    const maps = cityMaps();
    const image = maps[themeOf()];
    const still = calm();
    const sharp = Math.min(2.5, window.devicePixelRatio || 1);
    const vehicles = scene.vehicles ?? [];
    const from = last.current;
    const begin = performance.now();
    if (logo?.current && !still) building.current ??= { parts: logoOf(logo.current), begin };
    let frame = 0;

    function draw(now: number) {
      frame = requestAnimationFrame(draw);
      const { clientWidth: width, clientHeight: height } = element;
      if (!image.complete || !width) return;
      if (element.width !== Math.round(width * sharp) || element.height !== Math.round(height * sharp)) {
        element.width = Math.round(width * sharp);
        element.height = Math.round(height * sharp);
      }
      const screen: Screen = { width, height, middle: middleOver(copy.current, height) };
      const millis = still ? Infinity : now - begin;
      const part = ease(Math.min(1, millis / MOVE_MILLIS));
      const start = from?.view ?? viewOf(COVER, screen);
      const parts = vehicles.map(({ at, to }, n) =>
        to === undefined ? mix(from?.parts[n] ?? at, at, part) : mix(at, to, Math.min(1, Math.max(0, millis) / DRIVE_MILLIS)));
      let view = between(start, viewOf(scene, screen), part);
      if (scene.drive && vehicles[0] && from && Math.abs(start.dim) < 0.01) view = follow(view, vehicles[0], parts[0]!);
      last.current = { view, parts };

      ctx!.setTransform(sharp, 0, 0, sharp, 0, 0);
      paint(ctx!, maps, themeOf(), scene, screen, { view, parts, shown: Math.min(1, Math.max(0, millis) / 600), time: still ? 0 : now / 1000 }, WORDS[savedLanguage()]);
      if (building.current) {
        const seconds = Math.max(0, now - building.current.begin) / 1000;
        const { land, live } = inkOf();
        ctx!.globalAlpha = 1 - soft(partOf(seconds, ...CITY_SECONDS));
        ctx!.fillStyle = land;
        ctx!.fillRect(0, 0, width, height);
        ctx!.globalAlpha = 1;
        drawLogo(ctx!, building.current.parts, screen, seconds, live);
      }
      // Without movement one drawing is enough.
      if (still) cancelAnimationFrame(frame);
    }
    frame = requestAnimationFrame(draw);
    const redraw = () => draw(performance.now());
    if (still) {
      image.addEventListener("load", redraw);
      window.addEventListener("resize", redraw);
    }
    return () => {
      cancelAnimationFrame(frame);
      image.removeEventListener("load", redraw);
      window.removeEventListener("resize", redraw);
    };
  }, [scene, copy, logo]);

  return <canvas ref={canvas} className="fp-welcome__map" aria-hidden="true" />;
}
