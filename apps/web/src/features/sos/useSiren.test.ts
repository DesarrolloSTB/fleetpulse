import { cleanup, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { useSiren } from "./useSiren";

const audio = { state: "running", currentTime: 0, destination: {}, tones: 0, resume: vi.fn(() => Promise.resolve()), close: vi.fn(() => Promise.resolve()) };

describe("useSiren", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    Object.assign(audio, { state: "running", tones: 0 });
    vi.stubGlobal("AudioContext", function () {
      const node = () => ({ connect: (next: unknown) => next, start: () => audio.tones++, stop() {}, frequency: {}, gain: {} });
      return Object.assign(audio, { createOscillator: node, createGain: node });
    });
  });
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
  });

  it("repeats the tone until it is turned off", () => {
    const { rerender } = renderHook(({ on }) => useSiren(on), { initialProps: { on: true } });
    const first = audio.tones;
    expect(first).toBeGreaterThan(0);
    vi.advanceTimersByTime(4_000);
    expect(audio.tones).toBeGreaterThan(first);

    rerender({ on: false });
    expect(audio.close).toHaveBeenCalledOnce();
    const last = audio.tones;
    vi.advanceTimersByTime(10_000);
    expect(audio.tones).toBe(last);
  });

  it("waits for the first click when the browser blocks the sound", () => {
    audio.state = "suspended";
    renderHook(() => useSiren(true));
    vi.advanceTimersByTime(10_000);
    expect(audio.tones).toBe(0);
    expect(audio.resume).toHaveBeenCalled();
    audio.state = "running";
    vi.advanceTimersByTime(2_000);
    expect(audio.tones).toBeGreaterThan(0);
  });
});
