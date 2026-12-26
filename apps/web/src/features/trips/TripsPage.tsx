import { useMemo, useState } from "react";
import { Button, GlassPicker, Loader } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import { TopBar } from "../../shell/TopBar";
import { lineKm } from "../map/lines";
import { useLivePositions } from "../map/useLivePositions";
import { useRouteWays } from "../routes/useRouteWays";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { MapPage } from "../shared/MapPage";
import { useVehicleList } from "../vehicles/useVehicleList";
import { DoneTripCard } from "./DoneTripCard";
import { TripForm, type TripStart } from "./TripForm";
import { TripQuestion, type Question } from "./TripQuestion";
import { TripSharePanel } from "./TripSharePanel";
import { TripsMap } from "./TripsMap";
import { useDoneTrips, useOpenTrips, useTripAction, useTripLines, type TripAction } from "./useTrips";
import { VehicleTripsCard } from "./VehicleTripsCard";
import { WayQuestion } from "./WayQuestion";
import { drawnTrips, type TripStep, type TripTab } from "./vehicleTrips";

const TABS = [
  { value: "now", label: "In progress" },
  { value: "next", label: "Planned" },
  { value: "done", label: "Done" },
] as const;
const EMPTY: Record<TripTab, { title: string; help: string }> = {
  now: { title: "No vehicle is on a trip now.", help: "A trip appears here when its vehicle starts." },
  next: { title: "No planned trips.", help: "Add a trip to a vehicle, and it waits here for its turn." },
  done: { title: "No trips in the last 7 days.", help: "A trip appears here when it ends." },
};
const COLORS = 4;

// Admin screen: what each vehicle does now, does next and already did, on the map (FTW-330).
export function TripsPage({ accessToken }: { accessToken: string }) {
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
  if (trips.isPending) list = <Loader label="Loading trips…" />;
  else if (!trips.data) list = <ErrorState message="Could not load the trips." onRetry={() => void trips.refetch()} />;
  else if (empty)
    list = (
      <EmptyState
        icon={routeIcon}
        title={EMPTY[tab].title}
        action={tab === "done" ? undefined : { label: "Plan a trip", onClick: () => setPlanning({ title: "New trip" }) }}
      >
        {EMPTY[tab].help}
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
              name={`Way ${ways.filter(({ routeId: id, name }) => id === way.routeId && name).length + 2}`}
            />
          )}
          <div className="fp-actions">
            {/* A route that was deleted cannot be used again. */}
            <Button type="button" variant="secondary" disabled={!routeId} onClick={() => again("Repeat trip", { customerId })}>Repeat</Button>
            <Button type="button" variant="secondary" disabled={!routeId} onClick={() => again("Return trip", { reverse: !reversed })}>Return trip</Button>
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
        onAdd={() => setPlanning({ title: "New trip", vehicleId: vehicle.vehicleId })}
      />
    ));

  return (
    <>
      <TopBar title="Trips">
        <Button type="button" onClick={() => setPlanning({ title: "New trip" })}>New trip</Button>
      </TopBar>
      <MapPage
        label="Trips"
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
          <GlassPicker label="Trips to show" options={TABS} value={tab} onChange={(next) => { setSelectedId(undefined); setTab(next); }} />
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
