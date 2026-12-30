import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Me } from "../../model/user";
import { LanguageProvider } from "../shared/language";
import { Entrance } from "./Entrance";
import { RoleWelcome } from "./RoleWelcome";
import { liveMap } from "../map/liveMap";
import { prepareFlight } from "../opening/flight";
import { askPhone, missingSteps } from "./phoneSteps";

const auth = vi.hoisted(() => ({ current: { isLoading: false, isAuthenticated: false, signinRedirect: vi.fn() } as Record<string, unknown> }));
vi.mock("react-oidc-context", () => ({ useAuth: () => auth.current, hasAuthParams: () => false }));
vi.mock("@tauri-apps/api/core", () => ({ isTauri: () => true }));
vi.mock("../opening/flight", () => ({ prepareFlight: vi.fn() }));
vi.mock("./phoneSteps", () => ({ missingSteps: vi.fn(), askPhone: vi.fn(() => Promise.resolve()) }));
// jsdom has no canvas: the camera is tested in camera.test.ts. Here the square of the logo lands at once.
vi.mock("./CityMap", async () => {
  const { useEffect } = await import("react");
  return { CityMap: ({ seed, onLand }: { seed?: object; onLand?: () => void }) => { useEffect(() => { if (seed) onLand?.(); }, [seed, onLand]); return null; } };
});
const wide = vi.fn(() => ({ matches: true }));
vi.stubGlobal("matchMedia", wide);

const driver: Me = { userId: "u7", accountId: "a1", name: "Carlos Paredes", role: "DRIVER", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true };
const title = () => screen.getByRole("heading", { level: 1 }).textContent;
const press = (name: string) => act(async () => { fireEvent.click(screen.getByRole("button", { name })); });
const pass = (millis: number) => act(() => vi.advanceTimersByTimeAsync(millis));

beforeEach(() => {
  vi.useFakeTimers();
  localStorage.clear();
  window.history.replaceState(null, "");
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.clearAllMocks();
  wide.mockReturnValue({ matches: true });
});

describe("general welcome", () => {
  const open = () => render(<LanguageProvider><Entrance><p>The app</p></Entrance></LanguageProvider>);

  it("shows its windows by itself, in the chosen language, and goes to the sign-in once", async () => {
    open();
    await pass(1_500);
    expect(title()).toBe("See every truck, every second.");
    await pass(5_400);
    expect(title()).toBe("Know when something goes wrong.");
    await press("ES");
    expect(title()).toBe("Entérate cuando algo sale mal.");
    expect(localStorage.getItem("fleetpulse-language")).toBe("es");
    await press("Iniciar sesión");
    await pass(900);
    expect(auth.current.signinRedirect).toHaveBeenCalledOnce();
    cleanup();
    open();
    expect(screen.getByText("The app")).toBeTruthy();
  });

  it("is not on a computer", () => {
    wide.mockReturnValue({ matches: false });
    open();
    expect(screen.getByText("The app")).toBeTruthy();
  });

  it("shows the opening while the session loads", () => {
    auth.current = { ...auth.current, isLoading: true };
    open();
    expect(screen.getByRole("status").textContent).toBe("Signing in…");
    auth.current = { ...auth.current, isLoading: false };
  });
});

describe("welcome of a user", () => {
  async function open() {
    const onDone = vi.fn();
    render(<QueryClientProvider client={new QueryClient()}><RoleWelcome me={driver} onDone={onDone} /></QueryClientProvider>);
    await pass(10);
    return onDone;
  }

  it("asks for each permission with its button and ends in the app", async () => {
    vi.mocked(missingSteps).mockResolvedValue(["location", "battery"]);
    const onDone = await open();
    expect(title()).toBe("Hi, Carlos");
    await press("Start");
    await press("Allow location");
    expect(askPhone).toHaveBeenLastCalledWith("location");
    await press("Not now");
    expect(askPhone).toHaveBeenCalledOnce();
    expect(title()).toBe("You are ready");
    await press("Go to my vehicle");
    expect(onDone).not.toHaveBeenCalled();
    await pass(1_300);
    expect(onDone).toHaveBeenCalledOnce();
  });

  it("goes on when the user refuses, returns with Back and can skip", async () => {
    vi.mocked(missingSteps).mockResolvedValue(["location", "notifications"]);
    vi.mocked(askPhone).mockRejectedValueOnce(new Error("denied"));
    await open();
    await press("Start");
    await press("Allow location");
    expect(title()).toBe("Always in control");
    act(() => { window.dispatchEvent(new PopStateEvent("popstate", { state: { welcome: 1 } })); });
    expect(title()).toBe("You decide when");
    await press("Skip");
    expect(title()).toBe("You are ready");
  });

  it("opens also when the phone does not answer", async () => {
    vi.mocked(missingSteps).mockRejectedValue(new Error("no plugin"));
    await open();
    await press("Start");
    expect(title()).toBe("You are ready");
  });

  it("gets the pictures of the map once, when the vehicles are on it (FTW-305)", async () => {
    wide.mockReturnValue({ matches: false });
    await open();
    await pass(2_000);
    expect(prepareFlight).not.toHaveBeenCalled();
    liveMap.placed = true;
    await pass(2_000);
    expect(prepareFlight).toHaveBeenCalledOnce();
    liveMap.placed = false;
  });

  it("does not get them when the user asked for less movement (FTW-305)", async () => {
    liveMap.placed = true;
    await open();
    await pass(2_000);
    expect(prepareFlight).not.toHaveBeenCalled();
    liveMap.placed = false;
  });
});
