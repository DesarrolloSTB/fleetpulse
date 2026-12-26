/** The map of Tulcán behind the welcome, the sign-in and the opening: OpenStreetMap data, drawn without names. */
export const CITY = { width: 1300, height: 1700 };

type Point = readonly [number, number];

function lineOf(text: string) {
  const points = text.split(" ").map((pair) => pair.split(",").map(Number) as unknown as Point);
  let length = 0;
  const marks = points.map(([x, y], n) => {
    const [lastX, lastY] = points[n - 1] ?? [x, y];
    return (length += Math.hypot(x - lastX, y - lastY));
  });
  return { points, marks, length };
}

/** Real streets, from the start to the end of each route. */
export const ROUTES = {
  trip: lineOf(
    "306,1307 876,868 885,862 893,856 901,849 909,843 918,837 969,797 975,790 979,784 980,776 978,769 973,761 945,726 939,718 935,712 932,706 930,702 930,698 931,695 934,691 939,686 944,681 952,675 1065,583 1072,576 1075,569 1076,561 1074,554 1069,546 956,397",
  ),
  avenue: lineOf("350,1165 780,824"),
  plan: lineOf("428,1384 872,1046 880,1040 888,1033 896,1027 904,1020 912,1013 1003,931"),
  detour: lineOf(
    "701,1174 790,1107 798,1102 805,1100 813,1101 820,1105 826,1112 969,1301 974,1309 975,1315 974,1319 969,1322 962,1322 938,1323",
  ),
};
export type RouteName = keyof typeof ROUTES;

function pointAt({ points, marks }: (typeof ROUTES)[RouteName], distance: number): Point {
  const next = Math.max(1, marks.findIndex((mark) => mark >= distance));
  const [from, to] = [points[next - 1]!, points[next]!];
  const part = (distance - marks[next - 1]!) / (marks[next]! - marks[next - 1]! || 1);
  return [from[0] + (to[0] - from[0]) * part, from[1] + (to[1] - from[1]) * part];
}

/** Half of a truck: the angle comes from its two ends, so it turns softly in a corner. */
const HALF = 16;

export function spotOn(name: RouteName, part: number) {
  const route = ROUTES[name];
  const distance = Math.min(1, Math.max(0, part)) * route.length;
  const [x, y] = pointAt(route, distance);
  const [backX, backY] = pointAt(route, Math.max(0, distance - HALF));
  const [frontX, frontY] = pointAt(route, Math.min(route.length, distance + HALF));
  return { x, y, angle: Math.atan2(frontY - backY, frontX - backX) };
}

/** The part of a route that is already done, to draw it. */
export function doneOf(name: RouteName, part: number): Point[] {
  const route = ROUTES[name];
  const distance = part * route.length;
  return [...route.points.filter((_, n) => route.marks[n]! < distance), pointAt(route, distance)];
}
