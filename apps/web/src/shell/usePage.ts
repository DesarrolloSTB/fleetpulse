import { startTransition, useEffect, useEffectEvent, useRef, useState } from "react";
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

/** Saves the page that waits for its entry, if any. */
let savePage: (() => void) | undefined;
/** The app takes out the entry of a closed panel. It is not a Back of the user, so it must not stop a page that they just touched. */
let leaving = false;
const hasPanel = () => Boolean(window.history.state?.panel);
const addPanel = () => window.history.pushState({ ...window.history.state, panel: true }, "");

/** Current page, kept in the browser history: Back returns to the previous page, also in the Android app (FTW-217). */
export function usePage() {
  const [entry, setEntry] = useState(() => entryOf(window.history.state));
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);

  const stop = () => {
    clearTimeout(timer.current);
    savePage = undefined;
  };

  useEffect(() => {
    const onPopState = (event: PopStateEvent) => {
      if (leaving) return;
      stop();
      setEntry(entryOf(event.state));
    };
    window.addEventListener("popstate", onPopState);
    return () => {
      stop();
      window.removeEventListener("popstate", onPopState);
    };
  }, []);

  const navigate: Navigate = (page, vehicleId, day) => {
    stop();
    const next = { page, vehicleId, day };
    const save = () => {
      const saved = window.history.state;
      // The entry of an open panel is not needed any more: the new page takes its place.
      if (entryOf(saved).page !== page) window.history[hasPanel() ? "replaceState" : "pushState"](next, "");
      else if (vehicleId) window.history.replaceState({ ...saved, ...next }, "");
    };
    // The same page again: only its entry can be missing. A notification opens another vehicle in it (FTW-120).
    if (page === entry.page && !vehicleId) return save();
    timer.current = setTimeout(() => {
      startTransition(() => setEntry(next));
      savePage = save;
      timer.current = setTimeout(save, REST_MILLIS);
    }, DROP_MILLIS);
  };
  return [entry.page, navigate, entry.vehicleId, entry.day] as const;
}

/** While a panel is open it has its own entry in the history, so Back closes it and the page stays (FTW-325). */
export function usePanelEntry(open: boolean, close: () => void) {
  const onPopState = useEffectEvent(() => {
    if (!hasPanel()) close();
  });
  const onLeft = useEffectEvent(() => {
    leaving = false;
    // The user opened another panel at the same time.
    if (open) addPanel();
  });
  useEffect(() => {
    // The entry of the panel goes after the one of its page.
    if (open || hasPanel()) savePage?.();
    if (open) {
      if (!hasPanel()) addPanel();
      window.addEventListener("popstate", onPopState);
      return () => window.removeEventListener("popstate", onPopState);
    }
    // Closed without Back: its entry goes out too. The timer keeps it to one step when React repeats the effect.
    if (hasPanel()) {
      const leave = setTimeout(() => {
        leaving = true;
        window.addEventListener("popstate", onLeft, { once: true });
        window.history.back();
      });
      return () => clearTimeout(leave);
    }
  }, [open]);
}
