import { startTransition, useEffect, useRef, useState } from "react";
import type { Navigate, Page } from "./menu";

interface Entry {
  page: Page;
  vehicleId?: string;
  day?: string;
}

// Stripe sends the customer back to /app/account/subscription (FTW-77).
const firstPage = (): Page => (window.location.pathname.endsWith("/account/subscription") ? "subscription" : "map");
const entryOf = (state: unknown): Entry => {
  const { page = firstPage(), vehicleId, day } = (state ?? {}) as Partial<Entry>;
  return { page, vehicleId, day };
};

// The drop of the bar is almost there. To draw a page stops a phone for some frames, and at the start of the movement they are seen.
const DROP_MILLIS = 220;
// Chrome on an iPhone stops 0.1 s for a new entry of the history, so it waits until nothing moves.
const REST_MILLIS = 700;

/** Current page, kept in the browser history: Back returns to the previous page, also in the Android app (FTW-217). */
export function usePage() {
  const [entry, setEntry] = useState(() => entryOf(window.history.state));
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);

  useEffect(() => {
    const onPopState = (event: PopStateEvent) => {
      clearTimeout(timer.current);
      setEntry(entryOf(event.state));
    };
    window.addEventListener("popstate", onPopState);
    return () => {
      clearTimeout(timer.current);
      window.removeEventListener("popstate", onPopState);
    };
  }, []);

  const navigate: Navigate = (page, vehicleId, day) => {
    clearTimeout(timer.current);
    const next = { page, vehicleId, day };
    const save = () => {
      if (entryOf(window.history.state).page !== page) window.history.pushState(next, "");
    };
    // The same page again: only its entry can be missing. A notification opens another vehicle in it (FTW-120).
    if (page === entry.page && !vehicleId) return save();
    timer.current = setTimeout(() => {
      startTransition(() => setEntry(next));
      timer.current = setTimeout(save, REST_MILLIS);
    }, DROP_MILLIS);
  };
  return [entry.page, navigate, entry.vehicleId, entry.day] as const;
}
