import { useEffect, useState } from "react";
import type { components } from "@fleetpulse/api-contract";
import { pageTexts } from "./texts";
import { trackUrl } from "./useTrack";

/** A new street can take some seconds to find, and the map service is shared: this is enough to follow the vehicle. */
export const STREET_MS = 30_000;

export interface Place {
  street: string;
  city: string;
}

const NOWHERE: Place = { street: "", city: "" };

/** A place of the link in words; empty when nobody knows it. */
async function fetchPlace(token: string, of: "VEHICLE" | "ORIGIN" | "DESTINATION" | "NEXT_ORIGIN" | "NEXT_DESTINATION"): Promise<Place> {
  try {
    const res = await fetch(`${trackUrl(token)}/address?of=${of}`);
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

export interface TripEnds {
  origin: Place;
  destination: Place;
}

/** Where the trip of now starts and ends, or the next one. A new {@link trip} has other places. */
export function useTripEnds(token: string, trip?: string, next = false): TripEnds {
  const [ends, setEnds] = useState({ origin: NOWHERE, destination: NOWHERE });
  useEffect(() => {
    if (!trip) return;
    let open = true;
    // One after the other: the server asks the map service for one place at a time.
    const load = async () => {
      const origin = await fetchPlace(token, next ? "NEXT_ORIGIN" : "ORIGIN");
      const destination = await fetchPlace(token, next ? "NEXT_DESTINATION" : "DESTINATION");
      if (open) setEnds({ origin, destination });
    };
    void load();
    return () => {
      open = false;
    };
  }, [token, trip, next]);
  return ends;
}

/** The city says where a trip goes, or the street when both ends are in the same city. */
const partOf = ({ origin, destination }: TripEnds) => (origin.city === destination.city ? "street" : "city");

/** "Quito". */
export const arrivalText = (ends: TripEnds) => ends.destination[partOf(ends)] || ends.destination.city || ends.destination.street;

/** The two names of a trip, or nothing until both are known. */
export function wayOf(ends: TripEnds): { from: string; to: string } | undefined {
  const { origin, destination } = ends;
  const part = partOf(ends);
  const [from, to] = [origin[part], destination[part]];
  return from && to ? { from, to } : undefined;
}
