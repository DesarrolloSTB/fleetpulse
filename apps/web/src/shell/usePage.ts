import { startTransition, useEffect, useRef, useState } from "react";
import type { Page } from "./menu";

// Stripe sends the customer back to /app/account/subscription (FTW-77).
const firstPage = (): Page => (window.location.pathname.endsWith("/account/subscription") ? "subscription" : "map");
const pageOf = (state: unknown): Page => (state as { page?: Page } | null)?.page ?? firstPage();

// The drop of the bar is almost there. To draw a page stops a phone for some frames, and at the start of the movement they are seen.
const DROP_MILLIS = 220;

/** Current page, kept in the browser history: Back returns to the previous page, also in the Android app (FTW-217). */
export function usePage() {
  const [page, setPage] = useState<Page>(() => pageOf(window.history.state));

  // The page that was asked for last, also while it waits for the drop.
  const target = useRef(page);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);

  useEffect(() => {
    const onPopState = (event: PopStateEvent) => {
      clearTimeout(timer.current);
      target.current = pageOf(event.state);
      setPage(target.current);
    };
    window.addEventListener("popstate", onPopState);
    return () => {
      clearTimeout(timer.current);
      window.removeEventListener("popstate", onPopState);
    };
  }, []);

  const navigate = (next: Page, vehicleId?: string) => {
    if (next === target.current) return;
    target.current = next;
    window.history.pushState(vehicleId ? { page: next, vehicleId } : { page: next }, "");
    clearTimeout(timer.current);
    timer.current = setTimeout(() => startTransition(() => setPage(next)), DROP_MILLIS);
  };
  return [page, navigate] as const;
}
