import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { slide } from "./slideFixture";
import { SlideToConfirm } from "./SlideToConfirm";

afterEach(cleanup);

function show(busy = false) {
  const asked = { onSlide: vi.fn(), onPress: vi.fn() };
  render(<SlideToConfirm label="Slide" busy={busy} {...asked} />);
  return asked;
}

const done = () => screen.getByRole("button").parentElement!.style.getPropertyValue("--done");

it("needs the slide to the end, and goes back before it", () => {
  const { onSlide } = show();
  slide("Slide", 0.9);
  expect(onSlide).not.toHaveBeenCalled();
  expect(done()).toBe("0");
  slide("Slide", 1.5);
  expect(onSlide).toHaveBeenCalledOnce();
});

it("does nothing with a tap of a finger or of a mouse", () => {
  const { onSlide, onPress } = show();
  slide("Slide", 0);
  fireEvent.click(screen.getByRole("button"), { detail: 1 });
  expect(onSlide).not.toHaveBeenCalled();
  expect(onPress).not.toHaveBeenCalled();
});

it("does not count when the system takes the finger, for example with a call", () => {
  const { onSlide } = show();
  slide("Slide", 1, "pointercancel");
  expect(onSlide).not.toHaveBeenCalled();
  expect(done()).toBe("0");
});

it("tells when a keyboard presses it", () => {
  const { onSlide, onPress } = show();
  fireEvent.click(screen.getByRole("button"), { detail: 0 });
  expect(onPress).toHaveBeenCalledOnce();
  expect(onSlide).not.toHaveBeenCalled();
});

it("does not move while it saves", () => {
  const { onSlide } = show(true);
  slide("Slide", 1);
  expect(onSlide).not.toHaveBeenCalled();
});
