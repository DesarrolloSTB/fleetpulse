import { screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

vi.mock("./App", () => ({ App: ({ apiBaseUrl }: { apiBaseUrl?: string }) => <p>API {apiBaseUrl}</p> }));

beforeEach(() => {
  vi.resetModules();
  document.body.innerHTML = '<div id="root"></div>';
});

afterEach(() => vi.unstubAllGlobals());

it("starts the page with the settings of the environment", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json({ apiBaseUrl: "https://qa.test/api" })));
  await import("./main");
  await waitFor(() => expect(screen.getByText("API https://qa.test/api")).toBeTruthy());
});

it("shows a message when the settings cannot be read", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response("", { status: 503 })));
  await import("./main");
  await waitFor(() => expect(screen.getByRole("alert").textContent).toBe("The tracking page could not load."));
});
