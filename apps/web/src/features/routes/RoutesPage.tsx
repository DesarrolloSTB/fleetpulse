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
import { StopLine } from "../trips/StopLine";
import { CALCULATION_LABELS } from "./calculationLabels";
import { RouteForm } from "./RouteForm";

function deleteError(error: unknown): string {
  return error instanceof ApiError && error.code === "ROUTE_IN_USE"
    ? "A planned trip still uses this route."
    : "Could not delete the route. Try again.";
}

// Admin screen: saved routes of the account (FTW-199). Distance and duration are calculation results only.
export function RoutesPage({ accessToken }: { accessToken: string }) {
  const queryClient = useQueryClient();
  const [creating, setCreating] = useState(false);
  const [deleting, setDeleting] = useState<SavedRoute | null>(null);
  const routes = useQuery({ queryKey: ["routes"], queryFn: () => fetchRoutes(accessToken) });
  const remove = useMutation({
    mutationFn: (id: string) => deleteRoute(accessToken, id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["routes"] });
      setDeleting(null);
    },
  });

  let content;
  if (routes.isPending) {
    content = <Loader label="Loading saved routes…" />;
  } else if (routes.isError && !routes.data) {
    content = <ErrorState message="Could not load the saved routes." onRetry={() => void routes.refetch()} />;
  } else if (routes.data?.length === 0) {
    content = (
      <EmptyState
        icon={bookmarkIcon}
        title="No saved routes yet."
        action={{ label: "Create your first route", onClick: () => setCreating(true) }}
      >
        Calculate a route on the map and save it to reuse it when planning trips.
      </EmptyState>
    );
  } else {
    content = (
      <table className="fp-table fp-table--compact">
        <caption className="fp-sr-only">Saved routes</caption>
        <thead>
          <tr>
            {["Name", "Route", "Type"].map((column) => (
              <th key={column} scope="col">
                {column}
              </th>
            ))}
            <th scope="col">
              <span className="fp-sr-only">Actions</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {routes.data?.map((route) => (
            <tr key={route.id}>
              <td data-label="Name">{route.name}</td>
              <td data-label="Route">
                <StopLine
                  stops={[
                    { id: "from", place: route.origin, state: "active" },
                    { id: "to", place: route.destination, state: "active" },
                  ]}
                />
              </td>
              <td data-label="Type">
                <span className="fp-tag">{CALCULATION_LABELS[route.calculationType]}</span>
              </td>
              <td>
                <Button type="button" variant="secondary" onClick={() => setDeleting(route)}>
                  Delete
                </Button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    );
  }

  return (
    <>
      <TopBar title="Saved routes">
        <Button type="button" onClick={() => setCreating(true)}>
          New route
        </Button>
      </TopBar>
      <div className="fp-content">{content}</div>
      {creating && <RouteForm accessToken={accessToken} onClose={() => setCreating(false)} />}
      {deleting && (
        <ConfirmDialog
          title="Delete route"
          message={`Delete ${routeName(deleting)}?`}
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

const routeName = (route: SavedRoute) => route.name ?? "this route";
