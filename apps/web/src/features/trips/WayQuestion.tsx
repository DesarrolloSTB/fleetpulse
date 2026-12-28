import { useState, type FormEvent } from "react";
import { Button } from "@fleetpulse/ui";
import type { RouteWay } from "../../model/trips";
import { useWayAnswer } from "../routes/useRouteWays";
import { useTexts } from "../shared/language";
import { TRIP_TEXTS } from "./texts";

export interface WayQuestionProps {
  accessToken: string;
  way: RouteWay;
  /** Kilometers of the road that was planned. */
  plannedKm: number;
  /** Name to propose. */
  name: string;
}

// View: the trip took a road that nobody saved. The admin keeps it with a name, or says that it was only that time (FTW-335).
export function WayQuestion({ accessToken, way, plannedKm, name: proposed }: WayQuestionProps) {
  const t = useTexts(TRIP_TEXTS);
  const [name, setName] = useState(proposed);
  const answer = useWayAnswer(accessToken);
  const save = (event: FormEvent) => {
    event.preventDefault();
    answer.mutate({ id: way.id, name: name.trim() });
  };
  return (
    <form className="fp-way" onSubmit={save}>
      <dl className="fp-way__km">
        <div>
          <dt>{t.drove}</dt>
          <dd>{way.distanceKm.toFixed(0)} km</dd>
        </div>
        {/* The map has this line dotted. */}
        <div data-planned>
          <dt>{t.knownWay}</dt>
          <dd>{plannedKm.toFixed(0)} km</dd>
        </div>
      </dl>
      <label>
        {t.wayName}
        <input className="fp-input" required maxLength={120} pattern=".*\S.*" value={name} onChange={(event) => setName(event.target.value)} />
      </label>
      <p>{t.wayText}</p>
      {answer.isError && <p role="alert">{t.answerNotSaved}</p>}
      <div className="fp-actions">
        <Button type="submit" disabled={answer.isPending}>{t.saveWay}</Button>
        <Button type="button" variant="secondary" disabled={answer.isPending} onClick={() => answer.mutate({ id: way.id })}>
          {t.onlyOnce}
        </Button>
      </div>
    </form>
  );
}
