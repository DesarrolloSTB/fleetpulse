import { bounds, point, type Map } from "leaflet";
import { mapColors } from "../map/PaintedTiles";
import { mapPainter, type MapLevel } from "./mapLevels";
import { partOf, soft } from "./motion";

/** The zoom of the map at the start of the flight: a province. */
const START_ZOOM = 8.3;
const TURN = -0.42;
/** A level begins to be seen, and covers the one before, when it is this much smaller than its size (powers of 2). */
const APPEARS = 0.7;
const COVERS = 0.2;
const MARGIN = 40;
/** A slow network does not stop the flight: it shows the pictures that are there. */
const WAIT_MILLIS = 2500;

/** The fall from the sky to the live map, with the pictures of the same map. The places are pixels of its last zoom. */
export function prepareFlight(map: Map, width: number, height: number) {
  const zoom = map.getZoom();
  const box = map.getContainer().getBoundingClientRect();
  const high = Math.min(-3, START_ZOOM - zoom);
  // The corner of the screen on the map. It is read in each frame: the map can follow a vehicle.
  const corner = () => map.getPixelBounds().min!.subtract([box.left, box.top]);
  const middle = map.getPixelBounds().getCenter();
  const first = corner();
  const vehicles = Array.from(map.getContainer().querySelectorAll(".fp-pin"), (pin) => {
    const { left, top, width: size } = pin.getBoundingClientRect();
    return { x: first.x + left + size / 2, y: first.y + top + size / 2 };
  });

  /** From 0, high in the sky, to 1, exactly the live map. */
  function viewAt(part: number) {
    const scale = 2 ** (high * (1 - part));
    const { x, y } = corner();
    // The vehicles go from the middle of the screen to their place.
    const [endX, endY] = [x + width / 2, y + height / 2];
    return { x: middle.x + ((endX - middle.x) * part) / scale, y: middle.y + ((endY - middle.y) * part) / scale, scale, turn: TURN * (1 - part) ** 1.6 };
  }

  /** When the camera is at a height, in powers of 2. */
  const partAt = (power: number) => Math.min(1, Math.max(0, 1 - power / high));

  /** All that the camera sees between two moments, and a little more: the map can move with its vehicle. */
  function seen(from: number, to: number) {
    const area = bounds([]);
    for (const step of [0, 0.25, 0.5, 0.75, 1]) {
      const { x, y, scale, turn } = viewAt(from + (to - from) * step);
      const [cos, sin] = [Math.cos(turn), Math.abs(Math.sin(turn))];
      const half = point(width * cos + height * sin, height * cos + width * sin).divideBy(2).add([MARGIN, MARGIN]).divideBy(scale);
      area.extend(point(x, y).subtract(half)).extend(point(x, y).add(half));
    }
    return area;
  }

  const painter = mapPainter(zoom);
  const levels: MapLevel[] = [];
  for (let level = 0, highest = false; !highest; level -= 2) {
    highest = level - 2 <= high - 1 || zoom + level < 2;
    levels.unshift(painter.paint(level, seen(highest ? 0 : partAt(level - APPEARS), partAt(level + 2 - COVERS))));
  }

  const flight = {
    loaded: false,
    viewAt,
    /** The moments with a new level. */
    news: levels.map(({ level }) => partAt(level - COVERS)),
    draw(ctx: CanvasRenderingContext2D, part: number) {
      const { x, y, scale, turn } = viewAt(part);
      ctx.setTransform(1, 0, 0, 1, 0, 0);
      ctx.clearRect(0, 0, width, height);
      ctx.translate(width / 2, height / 2);
      ctx.rotate(turn);
      ctx.scale(scale, scale);
      ctx.translate(-x, -y);
      const shown = levels.map(({ level }, n) => (n === 0 ? 1 : soft(partOf(Math.log2(scale), level - APPEARS, level - COVERS))));
      const bottom = levels.map(({ missing }, n) => missing === 0 && shown[n] === 1).lastIndexOf(true);
      levels.forEach(({ picture, left, top, size }, n) => {
        if (n < bottom || shown[n] === 0) return;
        ctx.globalAlpha = shown[n]!;
        ctx.drawImage(picture, left, top, picture.width * size, picture.height * size);
      });
    },
    /** The vehicles of the user on the screen. */
    vehiclesAt(part: number) {
      const { x, y, scale, turn } = viewAt(part);
      const [cos, sin] = [Math.cos(turn), Math.sin(turn)];
      return vehicles.map((spot) => {
        const [dx, dy] = [(spot.x - x) * scale, (spot.y - y) * scale];
        return { x: width / 2 + dx * cos - dy * sin, y: height / 2 + dx * sin + dy * cos };
      });
    },
  };
  const wait = new Promise((done) => setTimeout(done, WAIT_MILLIS));
  void Promise.race([painter.loaded(), wait])
    .then(() => painter.color(levels, mapColors()))
    .then(() => (flight.loaded = true));
  return flight;
}
export type Flight = ReturnType<typeof prepareFlight>;
