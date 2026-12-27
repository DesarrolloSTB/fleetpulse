import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { usePage } from "./usePage";

const back = (state: unknown) => act(() => void window.dispatchEvent(new PopStateEvent("popstate", { state })));

/** The drop is almost there: the page is drawn. */
const drop = () => act(() => void vi.advanceTimersByTime(220));
/** Nothing moves: the history has the page. */
const rest = () => act(() => void vi.advanceTimersByTime(700));

describe("usePage", () => {
  beforeEach(() => void vi.useFakeTimers());
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
    window.history.replaceState(null, "", "/");
  });

  it("saves each page in the history and goes back to the previous one", () => {
    const { result } = renderHook(() => usePage());
    expect(result.current[0]).toBe("map");

    act(() => result.current[1]("vehicles"));
    expect(result.current[0]).toBe("map");
    drop();
    expect(result.current[0]).toBe("vehicles");
    expect(window.history.state).toBeNull();
    rest();
    expect(window.history.state).toEqual({ page: "vehicles" });

    back(null);
    expect(result.current[0]).toBe("map");
  });

  it("opens the last page after two fast taps, also when it is the first one", () => {
    const { result } = renderHook(() => usePage());
    const entries = window.history.length;
    act(() => result.current[1]("alerts"));
    act(() => result.current[1]("map"));
    drop();
    rest();
    expect(result.current[0]).toBe("map");
    expect(window.history.length).toBe(entries);
  });

  it("gives the vehicle of a page at once and after Back", () => {
    const { result } = renderHook(() => usePage());
    act(() => result.current[1]("history", "v1"));
    drop();
    expect(result.current[2]).toBe("v1");
    rest();
    expect(window.history.state).toEqual({ page: "history", vehicleId: "v1" });
    back({ page: "history", vehicleId: "v2" });
    expect(result.current[2]).toBe("v2");
  });

  it("opens another vehicle in the same page without a new entry", () => {
    const { result } = renderHook(() => usePage());
    const entries = window.history.length;
    act(() => result.current[1]("map", "v1"));
    drop();
    rest();
    expect(result.current[0]).toBe("map");
    expect(result.current[2]).toBe("v1");
    expect(window.history.length).toBe(entries);
  });

  it("gives the day of a page too", () => {
    const { result } = renderHook(() => usePage());
    act(() => result.current[1]("history", "v1", "2026-12-23"));
    drop();
    expect(result.current[3]).toBe("2026-12-23");
    rest();
    expect(window.history.state).toEqual({ page: "history", vehicleId: "v1", day: "2026-12-23" });
  });

  it("adds no entry when the user returns before the page is saved", () => {
    const { result } = renderHook(() => usePage());
    const entries = window.history.length;
    act(() => result.current[1]("alerts"));
    drop();
    act(() => result.current[1]("map"));
    drop();
    rest();
    expect(result.current[0]).toBe("map");
    expect(window.history.length).toBe(entries);
  });

  it("does not open a page that waits when the user goes back", () => {
    const { result } = renderHook(() => usePage());
    act(() => result.current[1]("alerts"));
    back(null);
    drop();
    expect(result.current[0]).toBe("map");
  });

  it("adds no entry when the page is already open", () => {
    const { result } = renderHook(() => usePage());
    const entries = window.history.length;

    act(() => result.current[1]("map"));
    expect(window.history.length).toBe(entries);
  });

  it("opens Subscription when Stripe sends the customer back", () => {
    window.history.replaceState(null, "", "/app/account/subscription?checkout=success");
    expect(renderHook(() => usePage()).result.current[0]).toBe("subscription");
  });

  it("opens the saved page after a reload", () => {
    window.history.replaceState({ page: "users" }, "");
    expect(renderHook(() => usePage()).result.current[0]).toBe("users");
  });
});
