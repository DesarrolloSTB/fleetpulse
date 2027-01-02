import { FromTo } from "@fleetpulse/ui";
import type { SavedRoute } from "../../model/trips";
import { placeLabel } from "../shared/format";
import { useTexts } from "../shared/language";
import { ROUTE_TEXTS } from "./texts";

/** From where to where, for a route and for a trip (FTW-378). */
export const RoutePath = ({ route: { origin, destination } }: { route: Pick<SavedRoute, "origin" | "destination"> }) => (
  <FromTo from={placeLabel(origin)} to={placeLabel(destination)} word={useTexts(ROUTE_TEXTS).to} />
);
