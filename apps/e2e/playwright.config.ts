import { defineConfig } from "@playwright/test";

// FTW-150: the E2E flows run in a real browser against the built `apps/web`
// (served by `vite preview`). Keycloak, the API and the STOMP socket are
// mocked in the test, so no backend or QA is needed.
export default defineConfig({
  testDir: "tests",
  testMatch: "*.e2e.ts",
  reporter: [["list"], ["html", { open: "never" }]],
  // Without the animation of the opening (FTW-301): on a slow computer it still moved the map during the test.
  use: { baseURL: "http://localhost:5173/", contextOptions: { reducedMotion: "reduce" } },
  webServer: {
    command: "pnpm --filter @fleetpulse/web exec vite preview --port 5173",
    url: "http://localhost:5173/",
    timeout: 120000,
    reuseExistingServer: !process.env.CI,
  },
});
