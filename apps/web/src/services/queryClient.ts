import { isTauri } from "@tauri-apps/api/core";
import { QueryClient } from "@tanstack/react-query";
import { ApiError } from "./apiClient";

const LIMIT_MILLIS = 10_000;

/** Cloudflare blocks a whole network for 10 seconds (FTW-339). Its 429 has no CORS headers, so the installed apps see a network error. */
const isLimited = (error: Error) => (error instanceof ApiError ? error.status === 429 : isTauri() && error instanceof TypeError);

/** For a read that is not worth a second try, except after the limit. */
export const retryLimited = (failures: number, error: Error) => failures < 1 && isLimited(error);

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // One retry: with three, the user waits almost a minute to see "Try again" (FTW-230).
      retry: 1,
      retryDelay: (failures, error) => (isLimited(error) ? LIMIT_MILLIS : 1000 * 2 ** failures),
    },
  },
});
