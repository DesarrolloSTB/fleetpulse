import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { GlassPicker } from "./GlassPicker";
import { GlassSlider } from "./GlassSlider";
import { useGlassDrag } from "./useGlassDrag";

const options = [
  { value: 1, label: "1x" },
  { value: 4, label: "4x" },
  { value: 16, label: "16x" },
];
const pointer = (target: HTMLElement, type: string, at = 0) => fireEvent(target, new MouseEvent(`pointer${type}`, { bubbles: true, clientX: at, clientY: at }));

/** Moves the finger over a track of 300 px. */
function drag(track: HTMLElement, from: number, to: number) {
  track.getBoundingClientRect = () => ({ left: 0, top: 0, width: 300, height: 300 }) as DOMRect;
  track.setPointerCapture = vi.fn();
  pointer(track, "down", from);
  pointer(track, "move", to);
  pointer(track, "up", to);
}

afterEach(cleanup);

it("picks another option with a tap, and nothing with a tap on the same one", () => {
  const onChange = vi.fn();
  render(<GlassPicker label="Speed" options={options} value={1} onChange={onChange} />);
  expect(screen.getByRole("button", { name: "1x" }).getAttribute("aria-pressed")).toBe("true");
  fireEvent.click(screen.getByRole("button", { name: "1x" }));
  expect(onChange).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole("button", { name: "4x" }));
  expect(onChange).toHaveBeenCalledExactlyOnceWith(4);
});

it("picks the option where the drop is let go, and takes a short movement as a tap", () => {
  const onChange = vi.fn();
  render(<GlassPicker label="Speed" options={options} value={1} onChange={onChange} />);
  const track = screen.getByRole("group", { name: "Speed" });
  drag(track, 50, 53);
  expect(onChange).not.toHaveBeenCalled();
  drag(track, 50, 900);
  expect(onChange).toHaveBeenCalledExactlyOnceWith(16);
});

it("shows the drop only while the finger is on the track", () => {
  render(<GlassPicker label="Speed" options={options} value={1} onChange={vi.fn()} />);
  const track = screen.getByRole("group", { name: "Speed" });
  pointer(track, "down");
  expect(track.className).toContain("fp-drag--press");
  pointer(track, "cancel");
  expect(track.className).not.toContain("fp-drag--press");
});

it("keeps the size of the drop in a browser without movementX, as the iPhone (FTW-263)", () => {
  render(<GlassPicker label="Speed" options={options} value={1} onChange={vi.fn()} />);
  const track = screen.getByRole("group", { name: "Speed" });
  track.getBoundingClientRect = () => ({ left: 0, top: 0, width: 300, height: 300 }) as DOMRect;
  track.setPointerCapture = vi.fn();
  pointer(track, "down", 50);
  pointer(track, "move", 150);
  const drop = track.querySelector<HTMLElement>(".fp-drag__drop")!;
  expect(Number(drop.style.getPropertyValue("--stretch"))).toBeCloseTo(0.08);
  expect(drop.style.getPropertyValue("--at")).toBe("1");
  // Then the drop takes its place from the track again.
  pointer(track, "up", 150);
  expect(drop.getAttribute("style")).toBe("");
});

it("waits where the finger let it go until the new option is active (FTW-263)", () => {
  vi.useFakeTimers();
  render(<GlassPicker label="Speed" options={options} value={1} onChange={vi.fn()} />);
  const track = screen.getByRole("group", { name: "Speed" });
  drag(track, 250, 250);
  expect(track.style.getPropertyValue("--at")).toBe("2");
  // It is glass until it arrives.
  expect(track.className).toContain("fp-drag--press");
  act(() => { vi.runAllTimers(); });
  expect(track.className).not.toContain("fp-drag--press");
  // Nobody changed the option: the drop goes back.
  act(() => { vi.runAllTimers(); });
  expect(track.style.getPropertyValue("--at")).toBe("0");
  vi.useRealTimers();
});

it("follows the height in a vertical track", () => {
  const onDrop = vi.fn();
  const Menu = () => <nav {...useGlassDrag({ count: 3, active: 0, vertical: true, onDrop })} />;
  render(<Menu />);
  drag(screen.getByRole("navigation"), 10, 150);
  expect(onDrop).toHaveBeenCalledExactlyOnceWith(1);
});

it("is a normal range input with a drop while it is pressed", () => {
  const onChange = vi.fn();
  const { rerender } = render(<GlassSlider aria-label="Position" min={0} max={4} value={1} onChange={onChange} />);
  const input = screen.getByRole("slider", { name: "Position" });
  const slider = input.parentElement!;
  expect(slider.style.getPropertyValue("--part")).toBe("0.25");
  pointer(input, "down");
  expect(slider.className).toContain("fp-slider--press");
  pointer(input, "up");
  expect(slider.className).toBe("fp-slider");
  fireEvent.change(input, { target: { value: "3" } });
  expect(onChange).toHaveBeenCalledOnce();
  // One point: there is no way to move.
  rerender(<GlassSlider aria-label="Position" min={0} max={0} value={0} onChange={onChange} />);
  expect(slider.style.getPropertyValue("--part")).toBe("0");
});
