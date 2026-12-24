/** Two images of the glass. "map" says how much each pixel moves (red is x, green is y) and "light" is
 *  the reflection of a lamp at the top left. Both are strong only at the curved edge. */
export function drawLens(width: number, height: number, radius: number, edge: number) {
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const context = canvas.getContext("2d")!;
  const map = context.createImageData(width, height);
  const light = context.createImageData(width, height);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const px = x + 0.5 - width / 2;
      const py = y + 0.5 - height / 2;
      const qx = Math.abs(px) - width / 2 + radius;
      const qy = Math.abs(py) - height / 2 + radius;
      const corner = Math.hypot(Math.max(qx, 0), Math.max(qy, 0));
      const inside = radius - corner - Math.min(Math.max(qx, qy), 0);
      const bend = Math.max(0, 1 - inside / edge) ** 2;
      const dx = (corner ? Math.max(qx, 0) / corner : Number(qx > qy)) * Math.sign(px);
      const dy = (corner ? Math.max(qy, 0) / corner : Number(qx <= qy)) * Math.sign(py);
      const at = (y * width + x) * 4;
      map.data.set([128 - 127 * bend * dx, 128 - 127 * bend * dy, 128, 255], at);
      const shine = Math.abs(0.75 * dx + 0.66 * dy) ** 5;
      const glow = 0.8 * Math.exp(-((inside / 1.6) ** 2)) + 0.16 * Math.exp(-inside / 7);
      light.data.set([255, 255, 255, 255 * shine * glow], at);
    }
  }
  const image = (data: ImageData) => {
    context.putImageData(data, 0, 0);
    return canvas.toDataURL();
  };
  return { map: image(map), light: image(light) };
}
