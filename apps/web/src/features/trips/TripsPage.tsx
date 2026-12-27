import { useMemo, useState } from "react";
import { Button, GlassPicker, Loader } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import { TopBar } from "../../shell/TopBar";
import { SHELL_TEXTS } from "../../shell/texts";
import { lineKm } from "../map/lines";
import { useLivePositions } from "../map/useLivePositions";
import { ROUTE_TEXTS } from "../routes/texts";
import { useRouteWays } from "../routes/useRouteWays";
import { useTexts } from "../shared/language";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { MapPage } from "../shared/MapPage";
import { useVehicleList } from "../vehicles/useVehicleList";
import { DoneTripCard } from "./DoneTripCard";
import { TRIP_TEXTS } from "./texts";
import { TripForm, type TripStart } from "./TripForm";
import { TripQuestion, type Question } from "./TripQuestion";
import { TripSharePanel } from "./TripSharePanel";
import { TripsMap } from "./TripsMap";
import { useDoneTrips, useOpenTrips, useTripAction, useTripLines, type TripAction } from "./useTrips";
import { VehicleTripsCard } from "./VehicleTripsCard";
import { WayQuestion } from "./WayQuestion";
import { drawnTrips, type TripStep, type TripTab } from "./vehicleTrips";

const TABS = ["now", "next", "done"] as const;
const COLORS = 4;

// Admin screen: what each vehicle does now, does next and already did, on the map (FTW-330).
export function TripsPage({ accessToken }: { accessToken: string }) {
  const t = useTexts(TRIP_TEXTS);
  const { way: wayName } = useTexts(ROUTE_TEXTS);
  const { trips: title } = useTexts(SHELL_TEXTS);
  const [tab, setTab] = useState<TripTab>("now");
  const [selectedId, setSelectedId] = useState<string>();
  const [planning, setPlanning] = useState<TripStart | null>(null);
  const [asking, setAsking] = useState<Question | null>(null);
  const [sharing, setSharing] = useState<TripStep | null>(null);
  const { rows } = useVehicleList(accessToken);
  useLivePositions(accessToken, useMemo(() => rows.map(({ id }) => id), [rows]));
  const open = useOpenTrips(accessToken);
  const done = useDoneTrips(accessToken, tab === "done");
  const trips = tab === "done" ? done : open;

  const vehicles = (open.data ?? []).filter(({ now, next, between }) => (tab === "now" ? now || between : next.length > 0));
  const ended = done.data ?? [];
  const colorOf = (vehicleId: string) => `fp-trip-${(Math.max(0, rows.findIndex(({ id }) => id === vehicleId)) % COLORS) + 1}`;
  const ways = useRouteWays(accessToken, tab === "done");
  const wayOf = (tripId: string) => ways.find(({ tripRouteId }) => tripRouteId === tripId);
  const drawn = drawnTrips(tab, vehicles, ended, selectedId).map((trip) => ({
    ...trip,
    color: colorOf(trip.step.list.vehicleId),
    driven: wayOf(trip.step.trip.id)?.line,
  }));
  const lines = useTripLines(accessToken, drawn.map(({ step }) => step));
  const toggle = (id: string) => setSelectedId((current) => (current === id ? undefined : id));
  const order = useTripAction(accessToken, () => {});
  /** The order changes at once. The rest asks first. */
  const act = (step: TripStep, action: TripAction) =>
    action === "up" || action === "down" ? order.mutate({ step, action }) : setAsking({ step, action });

  const empty = tab === "done" ? ended.length === 0 : vehicles.length === 0;
  let list;
  if (trips.isPending) list = <Loader label={t.loading} />;
  else if (!trips.data) list = <ErrorState message={t.notLoaded} onRetry={() => void trips.refetch()} />;
  else if (empty)
    list = (
      <EmptyState
        icon={routeIcon}
        title={t.empty[tab].title}
        action={tab === "done" ? undefined : { label: t.planTrip, onClick: () => setPlanning({ title: t.newTrip }) }}
      >
        {t.empty[tab].help}
      </EmptyState>
    );
  else if (tab === "done")
    list = ended.map((step) => {
      const { list: { vehicleId }, trip: { routeId, reversed, customerId } } = step;
      const way = wayOf(step.trip.id);
      const again = (title: string, start: Partial<TripStart>) => setPlanning({ title, vehicleId, routeId, reverse: reversed, ...start });
      return (
        <DoneTripCard key={step.trip.id} step={step} color={colorOf(vehicleId)} open={step.trip.id === selectedId} onToggle={() => toggle(step.trip.id)} way={way}>
          {way && !way.name && (
            <WayQuestion
              accessToken={accessToken}
              way={way}
              plannedKm={lineKm(lines?.get(step.trip.id) ?? [])}
              name={wayName(ways.filter(({ routeId: id, name }) => id === way.routeId && name).length + 2)}
            />
          )}
          <div className="fp-actions">
            {/* A route that was deleted cannot be used again. */}
            <Button type="button" variant="secondary" disabled={!routeId} onClick={() => again(t.repeatTrip, { customerId })}>{t.repeat}</Button>
            <Button type="button" variant="secondary" disabled={!routeId} onClick={() => again(t.returnTrip, { reverse: !reversed })}>{t.returnTrip}</Button>
          </div>
        </DoneTripCard>
      );
    });
  else
    list = vehicles.map((vehicle) => (
      <VehicleTripsCard
        key={vehicle.vehicleId}
        vehicle={vehicle}
        color={colorOf(vehicle.vehicleId)}
        line={vehicle.now && lines?.get(vehicle.now.trip.id)}
        position={rows.find(({ id }) => id === vehicle.vehicleId)?.position ?? null}
        planned={tab === "next"}
        open={vehicle.vehicleId === selectedId}
        onToggle={() => toggle(vehicle.vehicleId)}
        onAction={act}
        onShare={setSharing}
        onAdd={() => setPlanning({ title: t.newTrip, vehicleId: vehicle.vehicleId })}
      />
    ));

  return (
    <>
      <TopBar title={title}>
        <Button type="button" onClick={() => setPlanning({ title: t.newTrip })}>{t.newTrip}</Button>
      </TopBar>
      <MapPage
        label={title}
        view={tab}
        map={
          <TripsMap
            trips={drawn}
            lines={lines}
            rows={tab === "done" ? [] : rows.filter(({ id }) => vehicles.some(({ vehicleId }) => vehicleId === id))}
            selectedId={selectedId}
            view={`${tab}-${selectedId ?? ""}`}
            onSelect={toggle}
          />
        }
      >
        <div className="fp-trips__tabs">
          <GlassPicker label={t.show} options={TABS.map((value) => ({ value, label: t.tabs[value] }))} value={tab} onChange={(next) => { setSelectedId(undefined); setTab(next); }} />
        </div>
        {Array.isArray(list) ? <ul className="fp-map-cards">{list}</ul> : list}
      </MapPage>
      {planning && <TripForm accessToken={accessToken} start={planning} onClose={() => setPlanning(null)} />}
      {asking && (
        <TripQuestion
          accessToken={accessToken}
          question={asking}
          position={rows.find(({ id }) => id === asking.step.list.vehicleId)?.position ?? null}
          onClose={() => setAsking(null)}
        />
      )}
      {sharing && <TripSharePanel accessToken={accessToken} step={sharing} onClose={() => setSharing(null)} />}
    </>
  );
}
