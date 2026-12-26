import { useEffect, useState } from "react";
import type { components } from "@fleetpulse/api-contract";

/** A new street can take some seconds to find, and the map service is shared: this is enough to follow the vehicle. */
export const STREET_MS = 30_000;

type Address = components["schemas"]["Address"];

/** The street of a place of the link; empty when nobody knows it. */
async function fetchStreet(token: string, of: "VEHICLE" | "ORIGIN" | "DESTINATION"): Promise<string> {
  try {
    const res = await fetch(`/api/public/track/${encodeURIComponent(token)}/address?of=${of}`);
    if (!res.ok) return "";
    const { street, nearPlace, city }: Address = await res.json();
    return street ?? (nearPlace ? `Near ${nearPlace}` : (city ?? ""));
  } catch {
    return "";
  }
}

/** Where the vehicle is, while it is on the map. */
export function useVehicleStreet(token: string, visible: boolean): string {
  const [street, setStreet] = useState("");
  useEffect(() => {
    if (!visible) return;
    let open = true;
    const load = async () => {
      const found = await fetchStreet(token, "VEHICLE");
      if (open) setStreet(found);
    };
    const timer = setInterval(load, STREET_MS);
    void load();
    return () => {
      open = false;
      clearInterval(timer);
      setStreet("");
    };
  }, [token, visible]);
  return street;
}

/** Where an active trip starts and ends. They stay after the arrival. */
export function useRouteStreets(token: string, active: boolean) {
  const [streets, setStreets] = useState({ origin: "", destination: "" });
  useEffect(() => {
    if (!active) return;
    let open = true;
    // One after the other: the server asks the map service for one place at a time.
    const load = async () => {
      const origin = await fetchStreet(token, "ORIGIN");
      const destination = await fetchStreet(token, "DESTINATION");
      if (open) setStreets({ origin, destination });
    };
    void load();
    return () => {
      open = false;
    };
  }, [token, active]);
  return streets;
}
