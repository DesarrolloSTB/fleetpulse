import { beforeEach, describe, expect, it, vi } from "vitest";

const init = vi.fn();
vi.mock("@sentry/react", () => ({ init: (options: unknown) => init(options) }));

const { initSentry, withoutQuery } = await import("./sentry");

describe("initSentry", () => {
  beforeEach(() => init.mockClear());

  it("does nothing without a DSN", () => {
    expect(initSentry({ sentryDsn: "", sentryEnvironment: "local" })).toBe(false);
    expect(init).not.toHaveBeenCalled();
  });

  it("starts Sentry with the DSN and the environment, without personal data", () => {
    expect(initSentry({ sentryDsn: "https://key@o1.ingest.sentry.io/1", sentryEnvironment: "qa" })).toBe(true);
    expect(init).toHaveBeenCalledWith(
      expect.objectContaining({
        dsn: "https://key@o1.ingest.sentry.io/1",
        environment: "qa",
        sendDefaultPii: false,
      }),
    );
  });

  it("strips the OIDC code and state from the URLs sent to Sentry", () => {
    initSentry({ sentryDsn: "https://key@o1.ingest.sentry.io/1", sentryEnvironment: "qa" });
    const options = init.mock.calls[0]![0] as {
      beforeSend: (event: { request?: { url?: string } }) => { request?: { url?: string } };
      beforeBreadcrumb: (crumb: { data?: Record<string, unknown> }) => { data?: Record<string, unknown> };
    };

    const event = options.beforeSend({ request: { url: "https://qa.example.com/app/callback?code=c&state=s" } });
    expect(event.request?.url).toBe("https://qa.example.com/app/callback");

    const crumb = options.beforeBreadcrumb({ data: { from: "/app/callback?code=c", to: "/app/", status_code: 200 } });
    expect(crumb.data).toEqual({ from: "/app/callback", to: "/app/", status_code: 200 });
    expect(withoutQuery(undefined)).toBeUndefined();
  });
});
