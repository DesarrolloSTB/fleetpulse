/**
 * The options of a Leaflet divIcon for the start (A) or the destination (B) of a route (FTW-342). Only fixed texts in this
 * HTML: no user text. The finger needs 44 pixels, and the tip is at the place.
 */
export function routePin(letter: "A" | "B", text: "A" | "B" | "✓" = letter) {
  return {
    className: `fp-route-pin fp-route-pin--${letter}`,
    html: `<i><b>${text}</b></i>`,
    iconSize: [44, 44] as [number, number],
    iconAnchor: [22, 42] as [number, number],
  };
}
