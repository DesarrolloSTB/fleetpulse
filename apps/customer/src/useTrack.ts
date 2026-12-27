import { useEffect, useState } from "react";
import type { components } from "@fleetpulse/api-contract";
import { distanceMeters, type Line } from "@fleetpulse/ui";

// The customer link has no login: polling the public endpoint is enough (FTW-62).
export const POLL_MS = 5000;
/** A phone can lose the network in the middle of a request: the page asks again. */
const TIMEOUT_MS = 15_000;
/** Cloudflare blocks a whole network for 10 seconds (FTW-339): these answers in a row are not a problem yet. */
const LIMITED_POLLS = 3;
/** A vehicle that stands still reports places some meters away: they are not part of its way. */
const WAY_STEP_M = 30;

export type Track = components["schemas"]["PublicTrack"];
type LineString = components["schemas"]["LineString"];

/** The link does not open anymore, or the page keeps trying. */
export type Problem = "ended" | "unknown" | "server" | "offline";

export const trackUrl = (token: string) => `/api/public/track/${encodeURIComponent(token)}`;

/** A line of the link; GeoJSON has the longitude first. */
async function fetchLine(url: string): Promise<Line | undefined> {
  try {
    const res = await fetch(url, { signal: AbortSignal.timeout(TIMEOUT_MS) });
    if (!res.ok) return undefined;
    const { coordinates = [] }: LineString = await res.json();
    return coordinates.map(([lon = 0, lat = 0]) => [lat, lon]);
  } catch {
    return undefined;
  }
}

/** The way with one more place. */
function withPlace(way: Line, place: Track["live"]): Line {
  if (!place) return way;
  const last = way.at(-1);
  return last && distanceMeters(last, place) < WAY_STEP_M ? way : [...way, [place.lat, place.lon]];
}

/** What tells one trip from the next one, in the link of a customer and in a private link. */
export const tripOf = ({ tripStatus, details }: Track) => tripStatus ?? details?.tripStartedAt;

/** What the link shows now, the route of its trip, and the way since a private link was created. */
export function useTrack(token: string) {
  const [track, setTrack] = useState<Track>();
  const [route, setRoute] = useState<Line>([]);
  const [way, setWay] = useState<Line>([]);
  const [problem, setProblem] = useState<Problem>();

  useEffect(() => {
    if (!token) return;
    const url = trackUrl(token);
    // Another trip can come in the same link: each new one reads the route again. Without an answer the page asks again.
    let drawn: string | undefined;
    // The server has the past of the way, and then each new position adds to it.
    let past: Line | undefined;
    // The vehicle slides to its new place: the line ends at the one before, and never goes ahead of it.
    let before: Track["live"];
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
          const trip = tripOf(next);
          if (trip !== drawn) {
            const line = trip ? await fetchLine(`${url}/route`) : [];
            if (line) drawn = trip;
            setRoute(line ?? []);
          }
          setTrack(next);
          setProblem(undefined);
          limited = 0;
          if (next.details) {
            const line = past ? undefined : await fetchLine(`${url}/positions`);
            past ??= line;
            const place = before;
            before = next.live;
            setWay((known) => withPlace(line ?? known, place));
          }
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

  return { track, route, way, problem };
}
