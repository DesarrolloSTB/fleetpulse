import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { ApiError, apiPost } from "./apiClient";
import { queryClient, retryLimited } from "./queryClient";

const LIMIT = new ApiError(429);
const NETWORK = new TypeError("Failed to fetch");

/** Reads like a screen: fetchQuery alone does not use the retry of the defaults. */
function read(queryFn: () => Promise<unknown>, retry = queryClient.getDefaultOptions().queries?.retry) {
  return queryClient.fetchQuery({ queryKey: ["me"], queryFn, retry }).catch(() => "failed");
}

beforeEach(() => vi.useFakeTimers());
afterEach(() => {
  queryClient.clear();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

it("asks the server only once more, after a second, when a read fails", async () => {
  const queryFn = vi.fn().mockRejectedValue(NETWORK);
  const result = read(queryFn);
  await vi.advanceTimersByTimeAsync(1000);
  expect(queryFn).toHaveBeenCalledTimes(2);
  expect(await result).toBe("failed");
});

it.each([
  ["a 429", LIMIT, false],
  ["a network error of an installed app", NETWORK, true],
])("waits 10 seconds after %s, and then loads", async (_, error, installed) => {
  vi.stubGlobal("isTauri", installed);
  const queryFn = vi.fn().mockRejectedValueOnce(error).mockResolvedValue("data");
  const result = read(queryFn);
  await vi.advanceTimersByTimeAsync(9_999);
  expect(queryFn).toHaveBeenCalledTimes(1);
  await vi.advanceTimersByTimeAsync(1);
  expect(await result).toBe("data");
});

it("fails when the limit is still there after the wait", async () => {
  const queryFn = vi.fn().mockRejectedValue(LIMIT);
  const result = read(queryFn);
  await vi.advanceTimersByTimeAsync(10_000);
  expect(await result).toBe("failed");
  expect(queryFn).toHaveBeenCalledTimes(2);
});

it("retries only the limit in the reads that have no other retry", async () => {
  const limited = vi.fn().mockRejectedValueOnce(LIMIT).mockResolvedValue("data");
  const result = read(limited, retryLimited);
  await vi.advanceTimersByTimeAsync(10_000);
  expect(await result).toBe("data");
  queryClient.clear();
  const broken = vi.fn().mockRejectedValue(new ApiError(500));
  expect(await read(broken, retryLimited)).toBe("failed");
  expect(broken).toHaveBeenCalledTimes(1);
});

it("never sends a write two times", async () => {
  vi.spyOn(console, "error").mockImplementation(() => {});
  const fetchMock = vi.fn().mockResolvedValue(new Response("", { status: 429 }));
  vi.stubGlobal("fetch", fetchMock);
  const save = queryClient.getMutationCache().build(queryClient, { mutationFn: () => apiPost("/v1/trips", "t", {}) });
  const result = save.execute(undefined).catch(() => "failed");
  await vi.advanceTimersByTimeAsync(60_000);
  expect(await result).toBe("failed");
  expect(fetchMock).toHaveBeenCalledTimes(1);
});
