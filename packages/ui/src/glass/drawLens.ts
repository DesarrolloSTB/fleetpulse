/** The glass bends and shines only this close to its border, in pixels. */
export const MAX_EDGE = 32;

/** Two images of the glass. "map" says how much each pixel moves (red is x, green is y) and "light" is
 *  the reflection of a lamp at the top left. Both are strong only at the curved edge. */
export function drawLens(width: number, height: number, radius: number, edge: number) {
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  // Both images are read: in the memory of the graphics card each one takes 15 ms on a phone.
  const context = canvas.getContext("2d", { willReadFrequently: true })!;
  const map = context.createImageData(width, height);
  const light = context.createImageData(width, height);
  const [moves, shines] = [new Uint32Array(map.data.buffer), new Uint32Array(light.data.buffer)];
  // Grey does not move a pixel, and white without alpha does not shine.
  moves.fill(0xff808080);
  shines.fill(0x00ffffff);
  // Between the corners all the rows are the same, and in a row all the pixels: they are copied (FTW-301).
  const reach = Math.max(MAX_EDGE, Math.ceil(radius));
  const isBetween = (at: number, size: number) => at > reach && at < size - reach;
  for (let y = 0; y < height; y++) {
    const row = y * width;
    if (isBetween(y, height)) {
      for (const pixels of [moves, shines]) pixels.copyWithin(row, reach * width, (reach + 1) * width);
      continue;
    }
    for (let x = 0; x < width; x++) {
      if (isBetween(x, width)) {
        for (const pixels of [moves, shines]) pixels.fill(pixels[row + reach]!, row + x, row + width - reach);
        x = width - reach;
      }
      const px = x + 0.5 - width / 2;
      const py = y + 0.5 - height / 2;
      const qx = Math.abs(px) - width / 2 + radius;
      const qy = Math.abs(py) - height / 2 + radius;
      const corner = Math.sqrt(Math.max(qx, 0) ** 2 + Math.max(qy, 0) ** 2);
      const inside = radius - corner - Math.min(Math.max(qx, qy), 0);
      const bend = Math.max(0, 1 - inside / edge) ** 2;
      const dx = (corner ? Math.max(qx, 0) / corner : Number(qx > qy)) * Math.sign(px);
      const dy = (corner ? Math.max(qy, 0) / corner : Number(qx <= qy)) * Math.sign(py);
      const at = (row + x) * 4;
      map.data[at] = 128 - 127 * bend * dx;
      map.data[at + 1] = 128 - 127 * bend * dy;
      const shine = Math.abs(0.75 * dx + 0.66 * dy) ** 5;
      const glow = 0.8 * Math.exp(-((inside / 1.6) ** 2)) + 0.16 * Math.exp(-inside / 7);
      light.data[at + 3] = 255 * shine * glow;
    }
  }
  const image = (data: ImageData) => {
    context.putImageData(data, 0, 0);
    return canvas.toDataURL();
  };
  return { map: image(map), light: image(light) };
}
