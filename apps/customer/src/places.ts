import { useEffect, useState } from "react";
import type { components } from "@fleetpulse/api-contract";
import { pageTexts } from "./texts";
import type { Track } from "./useTrack";

/** A new street can take some seconds to find, and the map service is shared: this is enough to follow the vehicle. */
export const STREET_MS = 30_000;

export interface Place {
  street: string;
  city: string;
}

const NOWHERE: Place = { street: "", city: "" };

/** A place of the link in words; empty when nobody knows it. */
async function fetchPlace(token: string, of: "VEHICLE" | "ORIGIN" | "DESTINATION"): Promise<Place> {
  try {
    const res = await fetch(`/api/public/track/${encodeURIComponent(token)}/address?of=${of}`);
    if (!res.ok) return NOWHERE;
    const { street, nearPlace, city = "" }: components["schemas"]["Address"] = await res.json();
    return { street: street ?? (nearPlace ? pageTexts().near(nearPlace) : ""), city };
  } catch {
    return NOWHERE;
  }
}

/** Where the vehicle is, while it is on the map. */
export function useVehiclePlace(token: string, visible: boolean): Place {
  const [place, setPlace] = useState(NOWHERE);
  useEffect(() => {
    if (!visible) return;
    let open = true;
    const load = async () => {
      const found = await fetchPlace(token, "VEHICLE");
      if (open) setPlace(found);
    };
    const timer = setInterval(load, STREET_MS);
    void load();
    return () => {
      open = false;
      clearInterval(timer);
      setPlace(NOWHERE);
    };
  }, [token, visible]);
  return place;
}

/** Where the trip starts and ends. The next trip of the same customer has other places. */
export function useTripEnds(token: string, status: Track["tripStatus"]) {
  const [ends, setEnds] = useState({ origin: NOWHERE, destination: NOWHERE });
  useEffect(() => {
    if (!status) return;
    let open = true;
    // One after the other: the server asks the map service for one place at a time.
    const load = async () => {
      const origin = await fetchPlace(token, "ORIGIN");
      const destination = await fetchPlace(token, "DESTINATION");
      if (open) setEnds({ origin, destination });
    };
    void load();
    return () => {
      open = false;
    };
  }, [token, status]);
  return ends;
}
