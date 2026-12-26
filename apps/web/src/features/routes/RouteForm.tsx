import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { SavedRoute, SavedRouteInput } from "../../model/trips";
import { createRoute, updateRoute } from "../../services/routeService";
import { Dialog } from "../shared/Dialog";
import { draftOf, EMPTY_DRAFT, toRouteInput } from "./routeDraft";
import { RouteFields } from "./RouteFields";

export interface RouteFormProps {
  accessToken: string;
  /** The route to change. Without it, the form makes a new one. */
  route?: SavedRoute;
  onClose: () => void;
}

// View: window to make or change a saved route (FTW-331).
export function RouteForm({ accessToken, route, onClose }: RouteFormProps) {
  const queryClient = useQueryClient();
  const [initial] = useState(() => (route ? draftOf(route) : EMPTY_DRAFT));
  const [draft, setDraft] = useState(initial);
  const input = toRouteInput(draft);
  const save = useMutation({
    mutationFn: (values: SavedRouteInput) =>
      route ? updateRoute(accessToken, route.id, values) : createRoute(accessToken, { ...values, listed: true }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["routes"] });
      onClose();
    },
  });
  return (
    <Dialog
      title={route ? "Change route" : "New route"}
      onClose={onClose}
      onSubmit={(event) => {
        event.preventDefault();
        if (input) save.mutate(input);
      }}
      changed={draft !== initial}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={!input || save.isPending}>
            Save route
          </Button>
        </>
      }
    >
      {route && <p>The trips that already have this route do not change.</p>}
      <RouteFields accessToken={accessToken} draft={draft} onChange={setDraft} />
      <label>
        Name (optional)
        <input
          value={draft.name}
          maxLength={120}
          placeholder={input?.name ?? "Tulcán → Quito"}
          onChange={(event) => setDraft({ ...draft, name: event.target.value })}
        />
      </label>
      {save.isError && (
        <p className="fp-panel__error" role="alert">
          Could not save the route. Try again.
        </p>
      )}
    </Dialog>
  );
}
