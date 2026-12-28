import { useSyncExternalStore } from "react";

// The same width as the phone rules of the apps.
const phone = () => window.matchMedia("(max-width: 1023px)");

/** True on a phone, also on its side, and on a tablet: the menu is a bottom bar there and a side menu on the rest. */
export function usePhone() {
  return useSyncExternalStore(
    (onChange) => {
      const query = phone();
      query.addEventListener("change", onChange);
      return () => query.removeEventListener("change", onChange);
    },
    () => phone().matches,
  );
}
