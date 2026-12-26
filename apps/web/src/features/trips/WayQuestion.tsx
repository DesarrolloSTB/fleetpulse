import { useState, type FormEvent } from "react";
import { Button } from "@fleetpulse/ui";
import type { RouteWay } from "../../model/trips";
import { useWayAnswer } from "../routes/useRouteWays";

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
          <dt>It drove</dt>
          <dd>{way.distanceKm.toFixed(0)} km</dd>
        </div>
        {/* The map has this line dotted. */}
        <div data-planned>
          <dt>Known way</dt>
          <dd>{plannedKm.toFixed(0)} km</dd>
        </div>
      </dl>
      <label>
        Name of this way
        <input className="fp-input" required maxLength={120} pattern=".*\S.*" value={name} onChange={(event) => setName(event.target.value)} />
      </label>
      <p>If you save it, a vehicle on this way does not get an off route alert.</p>
      {answer.isError && <p role="alert">Could not save your answer. Try again.</p>}
      <div className="fp-actions">
        <Button type="submit" disabled={answer.isPending}>Save this way</Button>
        <Button type="button" variant="secondary" disabled={answer.isPending} onClick={() => answer.mutate({ id: way.id })}>
          Only this time
        </Button>
      </div>
    </form>
  );
}
