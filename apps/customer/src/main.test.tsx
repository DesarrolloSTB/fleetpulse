import { screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { initSentry } from "./observability/sentry";

vi.mock("./App", () => ({ App: () => <p>Tracking page</p> }));
vi.mock("./observability/sentry", () => ({ initSentry: vi.fn() }));

beforeEach(() => {
  vi.resetModules();
  document.body.innerHTML = '<div id="root"></div>';
});

afterEach(() => vi.unstubAllGlobals());

it("starts the page with the settings of the environment", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json({ sentryEnvironment: "qa" })));
  await import("./main");
  await waitFor(() => expect(screen.getByText("Tracking page")).toBeTruthy());
  expect(initSentry).toHaveBeenCalledWith({ sentryEnvironment: "qa" });
});

it("shows a message when the settings cannot be read", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response("", { status: 503 })));
  await import("./main");
  await waitFor(() => expect(screen.getByRole("alert").textContent).toBe("The tracking page could not load."));
});
