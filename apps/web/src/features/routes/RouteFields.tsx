import type { CalculationType } from "../../model/trips";
import { useLanguage } from "../shared/language";
import { fallbackWarning } from "./pathType";
import { PlaceField } from "./PlaceField";
import { PLAN_TEXTS } from "./planTexts";
import type { End } from "./routeDraft";
import { ROUTE_TEXTS } from "./texts";
import type { RoutePlan } from "./useRoutePlan";

export interface RouteFieldsProps {
  accessToken: string;
  plan: RoutePlan;
  /** In a trip the vehicle already says which path it needs. */
  askType?: boolean;
}

const ENDS = [
  { end: "origin", letter: "A" },
  { end: "destination", letter: "B" },
] as const;

// View: the two ends of a new route and its path, which is calculated alone (FTW-331, FTW-342).
export function RouteFields({ accessToken, plan, askType = true }: RouteFieldsProps) {
  const [language] = useLanguage();
  const t = PLAN_TEXTS[language];
  const { paths, path: pathLabel, start, destination } = ROUTE_TEXTS[language];
  const { draft, path, ends } = plan;
  const { type } = draft;
  const warning = path.data && fallbackWarning(type, path.data.calculationType, language);
  const noteOf = (end: End) => {
    const { place, near, looking } = ends[end];
    if (looking) return t.lookingAddress;
    if (place && !place.name) return t.noAddress;
    if (end === "origin" && plan.why) return plan.why;
    return near && !place?.name?.startsWith(near) ? t.near(near) : undefined;
  };
  return (
    <>
      <div className="fp-ends">
        {ENDS.map(({ end, letter }) => (
          <PlaceField
            key={end}
            accessToken={accessToken}
            letter={letter}
            label={end === "origin" ? start : destination}
            place={draft[end]}
            note={noteOf(end)}
            next={plan.next === end}
            known={end === "origin" ? plan.starts : undefined}
            onFocus={() => plan.choose(end)}
            onPlace={(place) => plan.place(end, place)}
            onRename={(name) => plan.change({ [end]: { ...draft[end], name } })}
          />
        ))}
      </div>
      {warning && <p className="fp-path-warning">{warning}</p>}
      {askType && (
        <label>
          {pathLabel}
          <select value={type} onChange={(event) => plan.change({ type: event.target.value as CalculationType })}>
            {(Object.keys(paths) as CalculationType[]).map((value) => (
              <option key={value} value={value}>
                {paths[value]}
              </option>
            ))}
          </select>
        </label>
      )}
    </>
  );
}
