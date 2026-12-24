import { startTransition, useEffect, useState } from "react";
import type { Page } from "./menu";

// Stripe sends the customer back to /app/account/subscription (FTW-77).
const firstPage = (): Page => (window.location.pathname.endsWith("/account/subscription") ? "subscription" : "map");
const pageOf = (state: unknown): Page => (state as { page?: Page } | null)?.page ?? firstPage();

/** Current page, kept in the browser history: Back returns to the previous page, also in the Android app (FTW-217). */
export function usePage() {
  const [page, setPage] = useState<Page>(() => pageOf(window.history.state));

  useEffect(() => {
    const onPopState = (event: PopStateEvent) => setPage(pageOf(event.state));
    window.addEventListener("popstate", onPopState);
    return () => window.removeEventListener("popstate", onPopState);
  }, []);

  const navigate = (next: Page, vehicleId?: string) => {
    if (next === page) return;
    window.history.pushState(vehicleId ? { page: next, vehicleId } : { page: next }, "");
    // The new page is drawn in small parts, so the drop of the bar does not stop while it moves.
    startTransition(() => setPage(next));
  };
  return [page, navigate] as const;
}
