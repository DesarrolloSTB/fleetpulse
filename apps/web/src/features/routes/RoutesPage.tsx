import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import bookmarkIcon from "../../assets/bookmark.svg";
import type { RouteWay, SavedRoute } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { deleteRoute, fetchRoutes } from "../../services/routeService";
import { TopBar } from "../../shell/TopBar";
import { SHELL_TEXTS } from "../../shell/texts";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { useTexts } from "../shared/language";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { MapPage } from "../shared/MapPage";
import { SHARED_TEXTS } from "../shared/texts";
import { TRIP_TEXTS } from "../trips/texts";
import { TripForm } from "../trips/TripForm";
import { RouteCard } from "./RouteCard";
import { RouteForm } from "./RouteForm";
import { RouteListHead } from "./RouteListHead";
import { ANY_CITY, findRoutes, validQuery, type RouteOrder } from "./routeSearch";
import { RoutesMap } from "./RoutesMap";
import { SingleRoutes } from "./SingleRoutes";
import { ROUTE_TEXTS } from "./texts";
import { useRouteWays, useWayAnswer } from "./useRouteWays";

// Admin screen: the known paths of the account, on a map (FTW-331). A route has no vehicle, no customer and no date.
export function RoutesPage({ accessToken }: { accessToken: string }) {
  const t = useTexts(ROUTE_TEXTS);
  const { remove: deleteText } = useTexts(SHARED_TEXTS);
  const { newTrip } = useTexts(TRIP_TEXTS);
  const { routes: title } = useTexts(SHELL_TEXTS);
  const queryClient = useQueryClient();
  const [selectedId, setSelectedId] = useState<string>();
  const [editing, setEditing] = useState<{ route?: SavedRoute } | null>(null);
  const [deleting, setDeleting] = useState<SavedRoute | null>(null);
  const [leaving, setLeaving] = useState<RouteWay | null>(null);
  const [planning, setPlanning] = useState<{ routeId: string; reverse: boolean } | null>(null);
  const [asked, setAsked] = useState(ANY_CITY);
  const [order, setOrder] = useState<RouteOrder>("used");
  const routes = useQuery({ queryKey: ["routes"], queryFn: () => fetchRoutes(accessToken) });
  const singles = useQuery({ queryKey: ["routes", "single"], queryFn: () => fetchRoutes(accessToken, false) }).data ?? [];
  const saved = routes.data ?? [];
  const query = validQuery(saved, asked);
  const found = findRoutes(saved, query, order);
  const drawn = [...found.map(({ route }) => route), ...singles.filter(({ id }) => id === selectedId)];
  const remove = useMutation({
    mutationFn: (id: string) => deleteRoute(accessToken, id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["routes"] });
      setDeleting(null);
    },
  });
  // A way without a name waits for its answer in Trips.
  const ways = useRouteWays(accessToken).filter(({ name }) => name);
  const removeWay = useWayAnswer(accessToken);
  const toggle = (id: string) => setSelectedId((current) => (current === id ? undefined : id));

  let list;
  if (routes.isPending) {
    list = <Loader label={t.loading} />;
  } else if (!routes.data) {
    list = <ErrorState message={t.notLoaded} onRetry={() => void routes.refetch()} />;
  } else if (routes.data.length === 0) {
    list = (
      <EmptyState
        icon={bookmarkIcon}
        title={t.empty}
        action={{ label: t.createFirst, onClick: () => setEditing({}) }}
      >
        {t.emptyText}
      </EmptyState>
    );
  } else {
    list = (
      <>
        <RouteListHead routes={saved} found={found.length} query={query} order={order} onQuery={setAsked} onOrder={setOrder} />
        <ul className="fp-map-cards">
          {found.map(({ route, back }) => (
            <RouteCard
              key={route.id}
              route={route}
              back={back}
              open={route.id === selectedId}
              onToggle={() => toggle(route.id)}
              ways={ways.filter(({ routeId }) => routeId === route.id)}
              onDeleteWay={(way) => { removeWay.reset(); setLeaving(way); }}
            >
              <div className="fp-actions">
                <Button type="button" onClick={() => setPlanning({ routeId: route.id, reverse: back })}>
                  {t.use}
                </Button>
                <Button type="button" variant="secondary" onClick={() => setEditing({ route })}>
                  {t.change}
                </Button>
                <Button type="button" variant="secondary" onClick={() => { remove.reset(); setDeleting(route); }}>
                  {deleteText}
                </Button>
              </div>
            </RouteCard>
          ))}
        </ul>
      </>
    );
  }

  return (
    <>
      <TopBar title={title}>
        <Button type="button" onClick={() => setEditing({})}>
          {t.newRoute}
        </Button>
      </TopBar>
      <MapPage
        label={title}
        view="list"
        map={<RoutesMap routes={drawn} ways={ways.filter(({ routeId }) => routeId === selectedId)} selectedId={selectedId} onSelect={toggle} />}
      >
        {list}
        <SingleRoutes accessToken={accessToken} routes={singles} selectedId={selectedId} onToggle={toggle} />
      </MapPage>
      {editing && <RouteForm accessToken={accessToken} route={editing.route} onClose={() => setEditing(null)} />}
      {planning && <TripForm accessToken={accessToken} start={{ title: newTrip, ...planning }} onClose={() => setPlanning(null)} />}
      {deleting && (
        <ConfirmDialog
          title={t.deleteTitle}
          message={t.deleteText(deleting.name)}
          confirmLabel={deleteText}
          danger
          busy={remove.isPending}
          error={remove.error && (remove.error instanceof ApiError && remove.error.code === "ROUTE_IN_USE" ? t.inUse : t.notDeleted)}
          onCancel={() => setDeleting(null)}
          onConfirm={() => remove.mutate(deleting.id)}
        />
      )}
      {leaving && (
        <ConfirmDialog
          title={t.deleteWay}
          message={t.deleteWayText(leaving.name ?? "")}
          confirmLabel={deleteText}
          danger
          busy={removeWay.isPending}
          error={removeWay.error && t.wayNotDeleted}
          onCancel={() => setLeaving(null)}
          onConfirm={() => removeWay.mutate({ id: leaving.id }, { onSuccess: () => setLeaving(null) })}
        />
      )}
    </>
  );
}
