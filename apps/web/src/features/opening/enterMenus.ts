const EASE = "cubic-bezier(0.2, 0.9, 0.25, 1)";
const MILLIS = 560;
const BARS = ".fp-topbar, .fp-phone__bar";
const PANELS = ".fp-sidebar, .fp-livemap__list, .fp-myvehicle__side";
// Each control, not their container: with an opacity, the container goes under the map until the end.
const REST = ".fp-map__status, .fp-map__follow, .leaflet-control, .fp-livemap__toggle";

export type MenuGroup = "bars" | "panels" | "rest";

/** The bars, the lists and the vehicles wait outside, already drawn, and enter over the last picture of the flight. */
export function prepareMenus(app: HTMLElement, map: DOMRect) {
  const groups: Record<MenuGroup, Animation[]> = { bars: [], panels: [], rest: [] };
  // opening.css puts the menus over the flight.
  app.dataset.arriving = "";
  const add = (group: MenuGroup, selector: string, from: (box: DOMRect) => Keyframe, options: (n: number) => KeyframeAnimationOptions = () => ({})) =>
    app.querySelectorAll(selector).forEach((element, n) => {
      const start = from(element.getBoundingClientRect());
      const animation = element.animate([start, {}], { duration: MILLIS, easing: EASE, fill: "backwards", ...options(n) });
      animation.pause();
      groups[group].push(animation);
    });

  add("bars", BARS, () => ({ translate: "0 -140%" }));
  add("bars", ".fp-tabbar", () => ({ translate: "0 140%" }), () => ({ delay: 70 }));
  // Below the map on a phone, at its left on a computer.
  add("panels", PANELS, ({ top }) => ({ translate: top >= map.bottom - 40 ? `0 ${window.innerHeight - map.bottom}px` : `${-map.left}px 0` }));
  add("panels", ".fp-sheet__panel", () => ({ translate: "0 60%" }));
  add("rest", REST, () => ({ opacity: 0 }));
  add("rest", ".fp-pin", () => ({ scale: "0.35" }), (n) => ({ duration: 460, delay: Math.min(n, 8) * 60, easing: "cubic-bezier(0.3, 1.7, 0.5, 1)" }));

  return {
    /** All of the group in the same frame. */
    play(group: MenuGroup) {
      for (const animation of groups[group]) animation.startTime = document.timeline.currentTime;
    },
    stop() {
      Object.values(groups).flat().forEach((animation) => animation.cancel());
      delete app.dataset.arriving;
    },
  };
}
