// Liquid glass: bends what is behind the edges of every .glass element, like a real lens.
// Only Chromium can use an SVG filter as backdrop. Other browsers get the reflection and the frosted glass of styles/glass.css.
const EDGE = 32; // width in px of the curved edge
const BEND = 28; // how many px the edge moves the background

/** Two images of the glass: "map" says how much each pixel moves (red is x, green is y),
 *  and "light" is the reflection of a lamp at the top left. It is strong only where the edge faces it. */
function drawGlass(w: number, h: number, radius: number) {
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d")!;
  const map = ctx.createImageData(w, h);
  const light = ctx.createImageData(w, h);
  // Grey does not move a pixel, and white without alpha does not shine
  new Uint32Array(map.data.buffer).fill(0xff808080);
  new Uint32Array(light.data.buffer).fill(0x00ffffff);
  const reach = Math.ceil(Math.max(EDGE, radius));
  for (let y = 0; y < h; y++) {
    const flat = y >= reach && y < h - reach;
    for (let x = 0; x < w; x++) {
      // The middle of the glass is flat: jump to the right edge
      if (flat && x === reach) x = Math.max(x, w - reach);
      const px = x + 0.5 - w / 2;
      const py = y + 0.5 - h / 2;
      const qx = Math.abs(px) - w / 2 + radius;
      const qy = Math.abs(py) - h / 2 + radius;
      const corner = Math.hypot(Math.max(qx, 0), Math.max(qy, 0));
      const inside = radius - corner - Math.min(Math.max(qx, qy), 0);
      const bend = Math.max(0, 1 - inside / EDGE) ** 2;
      const nx = corner ? Math.max(qx, 0) / corner : Number(qx > qy);
      const ny = corner ? Math.max(qy, 0) / corner : Number(qx <= qy);
      const [dx, dy] = [nx * Math.sign(px), ny * Math.sign(py)];
      const at = (y * w + x) * 4;
      map.data[at] = 128 - 127 * bend * dx;
      map.data[at + 1] = 128 - 127 * bend * dy;
      const shine = Math.abs(0.75 * dx + 0.66 * dy) ** 5;
      light.data[at + 3] = 255 * shine * (0.8 * Math.exp(-((inside / 1.6) ** 2)) + 0.16 * Math.exp(-inside / 7));
    }
  }
  return [map, light].map((image) => {
    ctx.putImageData(image, 0, 0);
    return canvas.toDataURL();
  });
}

/** One lens for the three colors: a lens for each one costs three times more, and the page did not scroll at 60 fps. */
function lensFilter(id: string, w: number, h: number, map: string) {
  return `<filter id="${id}" filterUnits="userSpaceOnUse" x="0" y="0" width="${w}" height="${h}" color-interpolation-filters="sRGB">
    <feImage href="${map}" x="0" y="0" width="${w}" height="${h}" result="map"/>
    <feDisplacementMap in="SourceGraphic" in2="map" scale="${2 * BEND}" xChannelSelector="R" yChannelSelector="G"/></filter>`;
}

const brands = (navigator as { userAgentData?: { brands: { brand: string }[] } }).userAgentData?.brands;
const lens = brands?.some((b) => b.brand === "Chromium");
if (!matchMedia("(prefers-reduced-transparency: reduce)").matches) {
  const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  svg.setAttribute("style", "position:absolute;width:0;height:0");
  document.body.append(svg);
  if (lens) document.documentElement.classList.add("lens");
  document.querySelectorAll<HTMLElement>(".glass").forEach((el, i) => {
    const holder = svg.appendChild(document.createElementNS(svg.namespaceURI, "g")) as SVGGElement;
    new ResizeObserver(() => {
      const [w, h] = [el.offsetWidth, el.offsetHeight];
      if (!w || !h) return;
      const [map, light] = drawGlass(w, h, Math.min(parseFloat(getComputedStyle(el).borderRadius), h / 2));
      el.style.setProperty("--glass-light", `url(${light})`);
      if (!lens) return;
      holder.innerHTML = lensFilter(`glass-${i}`, w, h, map);
      el.style.backdropFilter = `url(#glass-${i}) blur(1.5px) saturate(140%)`;
    }).observe(el);
  });
}
