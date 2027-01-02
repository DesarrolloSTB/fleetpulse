import { FromTo } from "@fleetpulse/ui";
import { wayOf, type TripEnds } from "./places";
import { pageTexts } from "./texts";

/** From where to where a trip goes, or the other text until the two names are known. */
export function Way({ ends, other }: { ends: TripEnds; other?: string }) {
  const way = wayOf(ends);
  return way ? <FromTo {...way} word={pageTexts().to} /> : other;
}
