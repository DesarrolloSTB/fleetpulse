import { useEffect, useState } from "react";

/** Keeps something on the screen while it leaves. The logo needs "atLeast" to be complete. */
export function useLeaving(here: boolean, atLeast: number, millis: number) {
  const [begin] = useState(() => performance.now());
  const [state, setState] = useState<"here" | "leaving" | "gone">("here");
  useEffect(() => {
    if (here) return;
    const wait = Math.max(0, atLeast - (performance.now() - begin));
    const timers = [setTimeout(() => setState("leaving"), wait), setTimeout(() => setState("gone"), wait + millis)];
    return () => timers.forEach(clearTimeout);
  }, [here, atLeast, millis, begin]);
  return here ? "here" : state;
}
