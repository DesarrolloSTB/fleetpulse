import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { SavedRoute } from "../../model/trips";
import { keepRoute } from "../../services/routeService";
import { useTexts } from "../shared/language";
import { PLAN_TEXTS } from "./planTexts";
import { savedName } from "./routeDraft";
import { SEARCH_TEXTS } from "./searchTexts";
import { ROUTE_TEXTS } from "./texts";

// View: the admin puts the route of one trip in Saved routes. Its path stays, and its name can change (FTW-360).
export function KeepRoute({ accessToken, route }: { accessToken: string; route: SavedRoute }) {
  const [name, setName] = useState(savedName(route.name));
  const { name: label } = useTexts(PLAN_TEXTS);
  const { saveRoute } = useTexts(ROUTE_TEXTS);
  const { notKept } = useTexts(SEARCH_TEXTS);
  const queryClient = useQueryClient();
  const keep = useMutation({
    mutationFn: () => keepRoute(accessToken, route.id, name.trim()),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["routes"] }),
  });
  const save = (event: FormEvent) => {
    event.preventDefault();
    keep.mutate();
  };
  return (
    <form className="fp-way" onSubmit={save}>
      <label>
        {label}
        <input className="fp-input" required maxLength={120} pattern=".*\S.*" value={name} onChange={(event) => setName(event.target.value)} />
      </label>
      {keep.isError && <p role="alert">{notKept}</p>}
      <div className="fp-actions">
        <Button type="submit" disabled={keep.isPending}>{saveRoute}</Button>
      </div>
    </form>
  );
}
