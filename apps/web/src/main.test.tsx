import { screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

vi.mock("@fleetpulse/ui/styles.css", () => ({}));
vi.mock("./config/runtimeConfig", () => ({
  loadConfig: vi.fn().mockResolvedValue({ apiBaseUrl: "http://localhost:8000/api" }),
}));
vi.mock("./features/signup/SignupPage", async (original) => ({
  ...(await original<typeof import("./features/signup/SignupPage")>()),
  SignupPage: ({ plan }: { plan: string }) => <h1>Sign up {plan}</h1>,
}));

beforeEach(() => {
  vi.resetModules();
  document.body.innerHTML = '<div id="root"></div>';
});
afterEach(() => window.history.replaceState(null, "", "/"));

it("starts the app and opens the public sign-up page without a login", async () => {
  window.history.replaceState(null, "", "/app/signup?plan=personal");

  await import("./main");

  await waitFor(() => expect(screen.getByRole("heading").textContent).toMatch(/^Sign up personal$/i));
});
