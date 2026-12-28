import { useTexts } from "../shared/language";
import { PLAN_TEXTS } from "./planTexts";
import { routeName } from "./routeDraft";
import type { RoutePlan } from "./useRoutePlan";

/** The name of the route: it is written alone with its two cities, and the person can change it (FTW-342). */
export function RouteNameField({ plan }: { plan: RoutePlan }) {
  const { name, origin, destination } = plan.draft;
  return (
    <label>
      {useTexts(PLAN_TEXTS).name}
      <input
        value={name ?? routeName(origin, destination)}
        maxLength={120}
        placeholder="Tulcán → Quito"
        onChange={(event) => plan.change({ name: event.target.value })}
      />
    </label>
  );
}
