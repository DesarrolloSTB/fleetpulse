import { drawLens } from "./drawLens";

// Liquid glass of the landing (FTW-237) for React: <div className="fp-glass" ref={liquidGlass}>.
// Only Chromium (Chrome, Edge, Windows app, Android app) bends the background; glass.css has the rest.
const brands = (navigator as { userAgentData?: { brands: { brand: string }[] } }).userAgentData?.brands;
const canBend = brands?.some(({ brand }) => brand === "Chromium") ?? false;
const SVG = "http://www.w3.org/2000/svg";
let count = 0;

/** Each color bends a little differently, so the edge shows a thin rainbow. */
function lensFilter(id: string, width: number, height: number, map: string, bend: number) {
  const colors = [1, 0.95, 0.9].map((amount, i) => {
    const keep = [0, 1, 2].map((row) => [0, 1, 2, 3, 4].map((n) => Number(n === i && row === i)).join(" ")).join(" ");
    return `<feDisplacementMap in="SourceGraphic" in2="map" scale="${2 * bend * amount}" xChannelSelector="R" yChannelSelector="G"/>
      <feColorMatrix values="${keep} 0 0 0 1 0" result="c${i}"/>`;
  });
  return `<filter id="${id}" filterUnits="userSpaceOnUse" x="0" y="0" width="${width}" height="${height}" color-interpolation-filters="sRGB">
    <feImage href="${map}" x="0" y="0" width="${width}" height="${height}" result="map"/>${colors.join("")}
    <feBlend in="c0" in2="c1" mode="screen" result="c01"/><feBlend in="c01" in2="c2" mode="screen"/></filter>`;
}

/** React ref: draws the lens with the size of the element, again when it changes, and cleans up. */
export function liquidGlass(element: HTMLElement | null) {
  if (!element || !canBend) return;
  const id = `fp-lens-${++count}`;
  const svg = document.createElementNS(SVG, "svg");
  svg.setAttribute("class", "fp-glass__filter");
  document.body.append(svg);
  const observer = new ResizeObserver(() => {
    const [width, height] = [element.offsetWidth, element.offsetHeight];
    if (!width || !height) return;
    const radius = Math.min(parseFloat(getComputedStyle(element).borderRadius), height / 2);
    // A small button has a thinner edge, so its text stays straight.
    const edge = Math.min(32, height / 4);
    const { map, light } = drawLens(width, height, radius, edge);
    svg.innerHTML = lensFilter(id, width, height, map, edge * 0.9);
    element.style.setProperty("--fp-lens", `url(#${id})`);
    element.style.setProperty("--fp-lens-light", `url(${light})`);
  });
  observer.observe(element);
  return () => {
    observer.disconnect();
    svg.remove();
  };
}
