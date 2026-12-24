import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { usePage } from "./usePage";

const back = (state: unknown) => act(() => void window.dispatchEvent(new PopStateEvent("popstate", { state })));

describe("usePage", () => {
  afterEach(() => {
    cleanup();
    window.history.replaceState(null, "", "/");
  });

  it("saves each page in the history and goes back to the previous one", () => {
    const { result } = renderHook(() => usePage());
    expect(result.current[0]).toBe("map");

    act(() => result.current[1]("vehicles"));
    expect(result.current[0]).toBe("vehicles");
    expect(window.history.state).toEqual({ page: "vehicles" });

    back(null);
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
