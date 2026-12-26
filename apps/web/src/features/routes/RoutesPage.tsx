import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import bookmarkIcon from "../../assets/bookmark.svg";
import type { SavedRoute } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { deleteRoute, fetchRoutes } from "../../services/routeService";
import { TopBar } from "../../shell/TopBar";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { MapPage } from "../shared/MapPage";
import { TripForm } from "../trips/TripForm";
import { RouteCard } from "./RouteCard";
import { RouteForm } from "./RouteForm";
import { RoutesMap } from "./RoutesMap";

function deleteError(error: unknown): string {
  return error instanceof ApiError && error.code === "ROUTE_IN_USE"
    ? "A planned trip still uses this route."
    : "Could not delete the route. Try again.";
}

// Admin screen: the known paths of the account, on a map (FTW-331). A route has no vehicle, no customer and no date.
export function RoutesPage({ accessToken }: { accessToken: string }) {
  const queryClient = useQueryClient();
  const [selectedId, setSelectedId] = useState<string>();
  const [editing, setEditing] = useState<{ route?: SavedRoute } | null>(null);
  const [deleting, setDeleting] = useState<SavedRoute | null>(null);
  const [planning, setPlanning] = useState<string | null>(null);
  const routes = useQuery({ queryKey: ["routes"], queryFn: () => fetchRoutes(accessToken) });
  const remove = useMutation({
    mutationFn: (id: string) => deleteRoute(accessToken, id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["routes"] });
      setDeleting(null);
    },
  });
  const toggle = (id: string) => setSelectedId((current) => (current === id ? undefined : id));

  let list;
  if (routes.isPending) {
    list = <Loader label="Loading saved routes…" />;
  } else if (!routes.data) {
    list = <ErrorState message="Could not load the saved routes." onRetry={() => void routes.refetch()} />;
  } else if (routes.data.length === 0) {
    list = (
      <EmptyState
        icon={bookmarkIcon}
        title="No saved routes yet."
        action={{ label: "Create your first route", onClick: () => setEditing({}) }}
      >
        Draw a path that your vehicles do many times, and use it in every trip.
      </EmptyState>
    );
  } else {
    list = (
      <ul className="fp-map-cards">
        {routes.data.map((route) => (
          <RouteCard key={route.id} route={route} open={route.id === selectedId} onToggle={() => toggle(route.id)}>
            <Button type="button" onClick={() => setPlanning(route.id)}>
              Use in a trip
            </Button>
            <Button type="button" variant="secondary" onClick={() => setEditing({ route })}>
              Change
            </Button>
            <Button type="button" variant="secondary" onClick={() => { remove.reset(); setDeleting(route); }}>
              Delete
            </Button>
          </RouteCard>
        ))}
      </ul>
    );
  }

  return (
    <>
      <TopBar title="Saved routes">
        <Button type="button" onClick={() => setEditing({})}>
          New route
        </Button>
      </TopBar>
      <MapPage
        label="Saved routes"
        view="list"
        map={<RoutesMap routes={routes.data ?? []} selectedId={selectedId} onSelect={toggle} />}
      >
        {list}
      </MapPage>
      {editing && <RouteForm accessToken={accessToken} route={editing.route} onClose={() => setEditing(null)} />}
      {planning && <TripForm accessToken={accessToken} start={{ title: "New trip", routeId: planning }} onClose={() => setPlanning(null)} />}
      {deleting && (
        <ConfirmDialog
          title="Delete route"
          message={`Delete ${deleting.name}? The trips that already have it do not change.`}
          confirmLabel="Delete"
          danger
          busy={remove.isPending}
          error={remove.error && deleteError(remove.error)}
          onCancel={() => setDeleting(null)}
          onConfirm={() => remove.mutate(deleting.id)}
        />
      )}
    </>
  );
}
