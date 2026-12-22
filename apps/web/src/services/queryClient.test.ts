import { expect, it, vi } from "vitest";
import { queryClient } from "./queryClient";

it("asks the server only once more when a read fails", async () => {
  vi.useFakeTimers();
  const read = vi.fn().mockRejectedValue(new Error("no answer"));
  const result = queryClient.fetchQuery({ queryKey: ["me"], queryFn: read, retry: queryClient.getDefaultOptions().queries?.retry }).catch(() => "failed");
  await vi.runAllTimersAsync();
  expect(await result).toBe("failed");
  expect(read).toHaveBeenCalledTimes(2);
  vi.useRealTimers();
});
