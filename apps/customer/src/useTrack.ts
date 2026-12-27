import { useEffect, useState } from "react";
import type { components } from "@fleetpulse/api-contract";
import type { Line } from "@fleetpulse/ui";

// The customer link has no login: polling the public endpoint is enough (FTW-62).
export const POLL_MS = 5000;
/** A phone can lose the network in the middle of a request: the page asks again. */
const TIMEOUT_MS = 15_000;
/** Cloudflare blocks a whole network for 10 seconds (FTW-339): these answers in a row are not a problem yet. */
const LIMITED_POLLS = 3;

export type Track = components["schemas"]["PublicTrack"];
type LineString = components["schemas"]["LineString"];

/** The link does not open anymore, or the page keeps trying. */
export type Problem = "ended" | "unknown" | "server" | "offline";

/** The planned route of the trip; GeoJSON has the longitude first. Without an answer the page asks again. */
async function fetchRoute(url: string): Promise<Line | undefined> {
  try {
    const res = await fetch(`${url}/route`, { signal: AbortSignal.timeout(TIMEOUT_MS) });
    if (!res.ok) return undefined;
    const { coordinates = [] }: LineString = await res.json();
    return coordinates.map(([lon = 0, lat = 0]) => [lat, lon]);
  } catch {
    return undefined;
  }
}

/** What the link shows now, and the route of its trip. */
export function useTrack(token: string) {
  const [track, setTrack] = useState<Track>();
  const [route, setRoute] = useState<Line>([]);
  const [problem, setProblem] = useState<Problem>();

  useEffect(() => {
    if (!token) return;
    const url = `/api/public/track/${encodeURIComponent(token)}`;
    // The customer can have a second trip in the same vehicle: each new state reads the route again.
    let drawn: Track["tripStatus"];
    // One request at a time: an old answer that is slow must not come after a new one.
    let busy = false;
    let limited = 0;
    const load = async () => {
      if (busy) return;
      busy = true;
      try {
        const res = await fetch(url, { signal: AbortSignal.timeout(TIMEOUT_MS) });
        if (res.ok) {
          const next: Track = await res.json();
          if (next.kind === "TRIP" && next.tripStatus !== drawn) {
            const line = await fetchRoute(url);
            if (line) drawn = next.tripStatus;
            setRoute(line ?? []);
          }
          setTrack(next);
          setProblem(undefined);
          limited = 0;
          // Delivered: nothing else changes.
          if (next.tripStatus === "ARRIVED" && drawn === "ARRIVED") clearInterval(timer);
        } else if (res.status === 404 || res.status === 410) {
          setProblem(res.status === 410 ? "ended" : "unknown");
          clearInterval(timer);
        } else if (res.status !== 429 || ++limited > LIMITED_POLLS) {
          setProblem("server");
        }
      } catch {
        setProblem("offline");
      } finally {
        busy = false;
      }
    };
    const timer = setInterval(load, POLL_MS);
    void load();
    return () => clearInterval(timer);
  }, [token]);

  return { track, route, problem };
}
