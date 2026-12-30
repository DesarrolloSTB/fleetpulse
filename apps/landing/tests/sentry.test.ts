import { captureException, init } from "@sentry/browser";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

vi.mock("@sentry/browser", () => ({ captureException: vi.fn(), init: vi.fn() }));

const listen = vi.fn();

function openPage(dataset: Record<string, string>) {
  vi.stubGlobal("document", { body: { dataset } });
  vi.stubGlobal("location", { origin: "https://example.test", pathname: "/legal/privacy" });
  vi.stubGlobal("addEventListener", listen);
  vi.stubGlobal("removeEventListener", vi.fn());
  return import("../src/lib/sentry");
}

beforeEach(() => vi.resetModules());
afterEach(() => {
  vi.unstubAllGlobals();
  vi.clearAllMocks();
});

it("does nothing without a DSN", async () => {
  await openPage({ sentryDsn: "" });
  expect(listen).not.toHaveBeenCalled();
});

it("reports the environment, the early errors and only the address of the page", async () => {
  await openPage({ sentryDsn: "https://public@example.test/1", sentryEnvironment: "qa" });
  const [[, onError], [, onLoad]] = listen.mock.calls as [string, (event?: object) => unknown][];
  const early = new Error("early");
  onError({ error: early });
  onError({ error: null });
  expect(init).not.toHaveBeenCalled();
  await onLoad();
  expect(vi.mocked(captureException).mock.calls).toEqual([[early]]);

  const options = vi.mocked(init).mock.calls[0]![0]!;
  expect(options).toMatchObject({ dsn: "https://public@example.test/1", environment: "qa", maxBreadcrumbs: 0 });
  const request = { url: "https://example.test/legal/privacy?email=a@b.c", headers: { Referer: "https://a.test/?q=1" } };
  expect(options.beforeSend!({ type: undefined, request }, {})).toEqual({
    request: { url: "https://example.test/legal/privacy" },
  });
});
