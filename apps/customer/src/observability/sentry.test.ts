import * as Sentry from "@sentry/react";
import { afterEach, expect, it, vi } from "vitest";
import { initSentry } from "./sentry";

vi.mock("@sentry/react", () => ({ init: vi.fn() }));

afterEach(() => {
  vi.clearAllMocks();
  vi.unstubAllEnvs();
});

it("leaves Sentry off with an empty DSN", () => {
  vi.stubEnv("VITE_SENTRY_DSN", "");
  initSentry();
  expect(Sentry.init).not.toHaveBeenCalled();
});

it("uses the runtime Sentry settings", () => {
  initSentry({ sentryDsn: "https://public@example.test/1", sentryEnvironment: "qa" });
  const [options] = vi.mocked(Sentry.init).mock.calls[0]!;
  expect(options.dsn).toBe("https://public@example.test/1");
  expect(options.environment).toBe("qa");
});

it("removes the share token from the error before sending", () => {
  vi.stubEnv("VITE_SENTRY_DSN", "https://public@example.test/1");
  vi.stubEnv("VITE_SENTRY_ENVIRONMENT", "qa");
  initSentry();
  const [options] = vi.mocked(Sentry.init).mock.calls[0]!;
  expect(options.environment).toBe("qa");
  expect(options.maxBreadcrumbs).toBe(0);
  const url = "https://example.test/track/secret?other=secret#secret";
  const event = options.beforeSend!({
    type: undefined,
    request: { url, headers: { Referer: url } },
    transaction: "GET /api/public/track/secret",
    breadcrumbs: [{ data: { from: url, to: url } }],
  }, {});
  expect(event).toEqual({
    request: { url: "https://example.test/track/[redacted]" },
    transaction: "GET /api/public/track/[redacted]",
  });
});
