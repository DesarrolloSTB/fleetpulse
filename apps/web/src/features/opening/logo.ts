export interface LogoPart {
  shape: Path2D;
  color: string;
}

/** The logo of the page, to draw it on a canvas: the three lanes of the F and then the other letters. */
export const logoOf = (mark: Element): LogoPart[] =>
  Array.from(mark.querySelectorAll("path"), (path) => ({
    shape: new Path2D(path.getAttribute("d")!),
    color: getComputedStyle(path).fill,
  }));

/** Units of the logo: its height, and the height of a lane. */
export const LOGO = { width: 2883, height: 316, lane: 88 };
/** The slant of the logo, as in Wordmark.tsx. */
export const lean = (ctx: CanvasRenderingContext2D) => ctx.transform(1, 0, -0.2126, 1, 67, 0);
