import { useEffect, useState } from "react";

/** A part of the screen that the user can close. The choice stays on this computer (FTW-248). */
export function useCollapsed(part: "menu" | "vehicles") {
  const key = `fleetpulse-${part}-collapsed`;
  const [collapsed, setCollapsed] = useState(() => localStorage.getItem(key) === "true");
  useEffect(() => localStorage.setItem(key, String(collapsed)), [key, collapsed]);
  return [collapsed, () => setCollapsed((value) => !value)] as const;
}
