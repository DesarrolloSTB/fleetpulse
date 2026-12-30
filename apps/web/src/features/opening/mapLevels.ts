import type { Bounds } from "leaflet";
import { TILES } from "../map/BaseMap";

const TILE = 256;
/** The time of each frame to put pictures together. More stops the logo. */
const WORK_MILLIS = 4;

/** One zoom of the map in one picture: the flight moves one or two pictures, not hundreds. */
export interface MapLevel {
  /** 0 is the zoom of the live map, -2 is two zooms higher. */
  level: number;
  picture: HTMLCanvasElement;
  /** The tiles that did not arrive yet. */
  missing: number;
  /** Its place and the size of its points, in pixels of the zoom of the live map. */
  left: number;
  top: number;
  size: number;
}

/** The tiles that the welcome asked for. To ask twice can take them out of the cache on a slow network (FTW-305). */
export const askedTiles = new Map<string, HTMLImageElement>();

const nextFrame = () => new Promise(requestAnimationFrame);

/** Puts together the tiles of the map, and then gives each picture the colors of the app. */
export function mapPainter(zoom: number) {
  const loads: Promise<void>[] = [];
  const work: (() => void)[] = [];
  let colored = false;

  function run() {
    const end = performance.now() + WORK_MILLIS;
    while (work.length > 0 && performance.now() < end) work.shift()!();
    if (work.length > 0) requestAnimationFrame(run);
  }

  return {
    /** The tiles that cover an area, in pixels of the zoom of the live map. */
    paint(level: number, { min, max }: Bounds): MapLevel {
      const size = TILE * 2 ** -level;
      const count = 2 ** (zoom + level);
      const [left, right] = [Math.floor(min!.x / size), Math.ceil(max!.x / size)];
      const [top, bottom] = [Math.max(0, Math.floor(min!.y / size)), Math.min(count, Math.ceil(max!.y / size))];
      const [columns, rows] = [right - left, bottom - top];
      const picture = document.createElement("canvas");
      Object.assign(picture, { width: columns * TILE, height: rows * TILE });
      const ctx = picture.getContext("2d");
      const one = { level, picture, missing: columns * rows, left: left * size, top: top * size, size: size / TILE };

      for (let n = 0; n < columns * rows; n++) {
        const [column, row] = [n % columns, Math.floor(n / columns)];
        const url = TILES.replace("{z}", String(zoom + level))
          .replace("{x}", String((((left + column) % count) + count) % count))
          .replace("{y}", String(top + row));
        const image = askedTiles.get(url) ?? new Image();
        if (!askedTiles.has(url)) image.src = url;
        askedTiles.set(url, image);
        const place = (done: () => void) => () => {
          // Too late: it does not have the colors.
          if (!colored) {
            ctx?.drawImage(image, column * TILE, row * TILE, TILE, TILE);
            one.missing--;
          }
          done();
        };
        const load = image.decode().then(() => {
          if (work.length === 0) requestAnimationFrame(run);
          return new Promise<void>((done) => work.push(place(done)));
        });
        loads.push(load.catch(() => void askedTiles.delete(url)));
      }
      return one;
    },
    loaded: () => Promise.all(loads),
    /** Once for each picture: a filter in each tile stops the logo, and on a moving canvas it makes Firefox slow. */
    async color(levels: MapLevel[], filter: string) {
      colored = true;
      for (const { picture } of levels) {
        await nextFrame();
        const ctx = picture.getContext("2d");
        if (!ctx) continue;
        ctx.filter = filter;
        ctx.globalCompositeOperation = "copy";
        ctx.drawImage(picture, 0, 0);
      }
    },
  };
}
