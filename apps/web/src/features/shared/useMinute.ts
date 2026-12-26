import { useEffect, useReducer } from "react";

/** Draws the component again each minute, so "4 min ago" stays true. */
export function useMinute(): void {
  const [, redraw] = useReducer((count: number) => count + 1, 0);
  useEffect(() => {
    const timer = setInterval(redraw, 60_000);
    return () => clearInterval(timer);
  }, []);
}
