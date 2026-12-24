import { drawLens, MAX_EDGE } from "./drawLens";

// Liquid glass of the landing (FTW-237) for React: <div className="fp-glass" ref={liquidGlass}>.
// Only Chromium (Chrome, Edge, Windows app, Android app) bends the background; the others only get the reflection.
const brands = (navigator as { userAgentData?: { brands: { brand: string }[] } }).userAgentData?.brands;
const canBend = brands?.some(({ brand }) => brand === "Chromium") ?? false;
const SVG = "http://www.w3.org/2000/svg";
const RESIZE_WAIT_MILLIS = 120;
const CACHED_LENSES = 40;
const lenses = new Map<string, ReturnType<typeof drawLens>>();
let count = 0;

/** Controls and cards of the same size share their images. */
function lensOf(width: number, height: number, radius: number, edge: number) {
  const key = `${width}x${height}x${radius}`;
  let lens = lenses.get(key);
  if (!lens) {
    lens = drawLens(width, height, radius, edge);
    if (lenses.size === CACHED_LENSES) lenses.delete(lenses.keys().next().value!);
    lenses.set(key, lens);
  }
  return lens;
}

const move = (scale: number) => `<feDisplacementMap in="SourceGraphic" in2="map" scale="${scale}" xChannelSelector="R" yChannelSelector="G"/>`;

/** Each color bends a little differently, so the edge shows a thin rainbow. It costs three times more: only
 *  for the drop under the finger, with --fp-glass-rainbow in its style (FTW-243). */
function rainbow(scale: number) {
  const colors = [1, 0.95, 0.9].map((amount, i) => {
    const keep = [0, 1, 2].map((row) => [0, 1, 2, 3, 4].map((n) => Number(n === i && row === i)).join(" ")).join(" ");
    return `${move(scale * amount)}<feColorMatrix values="${keep} 0 0 0 1 0" result="c${i}"/>`;
  });
  return `${colors.join("")}<feBlend in="c0" in2="c1" mode="screen" result="c01"/><feBlend in="c01" in2="c2" mode="screen"/>`;
}

function lensFilter(id: string, width: number, height: number, map: string, effect: string) {
  return `<filter id="${id}" filterUnits="userSpaceOnUse" x="0" y="0" width="${width}" height="${height}" color-interpolation-filters="sRGB">
    <feImage href="${map}" x="0" y="0" width="${width}" height="${height}" result="map"/>
    ${effect}</filter>`;
}

/** React ref: draws the lens with the size of the element, again when it changes, and cleans up. */
export function liquidGlass(element: HTMLElement | null) {
  if (!element) return;
  const id = `fp-lens-${++count}`;
  const svg = document.createElementNS(SVG, "svg");
  svg.setAttribute("class", "fp-glass__filter");
  document.body.append(svg);
  let timer = 0;
  let drawn = false;

  function draw(target: HTMLElement) {
    const [width, height] = [target.offsetWidth, target.offsetHeight];
    if (!width || !height) return;
    const style = getComputedStyle(target);
    const radius = Math.min(Number.parseFloat(style.borderRadius), height / 2);
    // A small button has a thinner edge, so its text stays straight.
    const edge = Math.min(MAX_EDGE, height / 4);
    const { map, light } = lensOf(width, height, radius, edge);
    const bend = Number(style.getPropertyValue("--fp-glass-bend")) || 1.8;
    const effect = style.getPropertyValue("--fp-glass-rainbow") ? rainbow : move;
    target.style.setProperty("--fp-lens-light", `url(${light})`);
    drawn = true;
    if (!canBend) return;
    svg.innerHTML = lensFilter(id, width, height, map, effect(bend * edge));
    target.style.setProperty("--fp-lens", `url(#${id})`);
  }

  const observer = new ResizeObserver(() => {
    clearTimeout(timer);
    // The first lens at once; while a window changes its size, only the last one.
    if (drawn) timer = window.setTimeout(draw, RESIZE_WAIT_MILLIS, element);
    else draw(element);
  });
  observer.observe(element);
  return () => {
    clearTimeout(timer);
    observer.disconnect();
    svg.remove();
  };
}
