import { fireEvent, screen } from "@testing-library/react";

/** Drags the circle of a slide. "share" 1 is the end of the track. */
export function slide(name: string, share: number, last: "pointerup" | "pointercancel" = "pointerup") {
  const circle = screen.getByRole("button", { name });
  // jsdom has no sizes, no pointer capture and no PointerEvent. 256 px of track leave 200 px to move.
  Object.defineProperty(circle.parentElement, "clientWidth", { value: 256, configurable: true });
  circle.setPointerCapture = () => {};
  const send = (type: string, clientX: number) => fireEvent(circle, new MouseEvent(type, { bubbles: true, clientX }));
  send("pointerdown", 20);
  send("pointermove", 20 + 200 * share);
  send(last, 20 + 200 * share);
}
