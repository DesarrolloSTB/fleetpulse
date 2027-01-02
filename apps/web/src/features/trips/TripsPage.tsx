import { useMemo, useState } from "react";
import { Button, GlassPicker, Loader } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import type { Me } from "../../model/user";
import { TopBar } from "../../shell/TopBar";
import { SHELL_TEXTS } from "../../shell/texts";
import { useLivePositions } from "../map/useLivePositions";
import { useRouteWays } from "../routes/useRouteWays";
import { useTexts } from "../shared/language";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { MapPage } from "../shared/MapPage";
import { sharingOf } from "../users/permissions";
import { VEHICLE_TEXTS } from "../vehicles/texts";
import { useVehicleList } from "../vehicles/useVehicleList";
import { DoneTrips } from "./DoneTrips";
import { TRIP_TEXTS } from "./texts";
import { TripForm } from "./TripForm";
import { TripQuestion, type Question } from "./TripQuestion";
import { TripSharePanel } from "./TripSharePanel";
import { changeStart, type TripStart } from "./tripStart";
import { TripsMap } from "./TripsMap";
import { useDoneTrips, useOpenTrips, useTripAction, useTripLines, type CardAction } from "./useTrips";
import { VehicleTripsCard } from "./VehicleTripsCard";
import { drawnTrips, type TripStep, type TripTab } from "./vehicleTrips";

const COLORS = 4;

// What each vehicle does now, does next and already did, on the map (FTW-330). A driver has only the list of their vehicle,
// and an owner only reads (FTW-343). The API checks both again.
export function TripsPage({ accessToken, me }: { accessToken: string; me: Me }) {
  const admin = me.role === "ACCOUNT_ADMIN";
  const driver = me.role === "DRIVER";
  const canPlan = admin || driver;
  const t = useTexts(TRIP_TEXTS);
  const { trips: title } = useTexts(SHELL_TEXTS);
  const { notAssigned, notAssignedText } = useTexts(VEHICLE_TEXTS);
  const [tab, setTab] = useState<TripTab>("now");
  /** Not chosen yet, or null when the person closed the card. */
  const [chosen, setChosen] = useState<string | null>();
  const [planning, setPlanning] = useState<TripStart | null>(null);
  const [asking, setAsking] = useState<Question | null>(null);
  const [sharing, setSharing] = useState<TripStep | null>(null);
  const { rows, state } = useVehicleList(accessToken);
  useLivePositions(accessToken, useMemo(() => rows.map(({ id }) => id), [rows]));
  const open = useOpenTrips(accessToken);
  const done = useDoneTrips(accessToken, tab === "done");
  const trips = tab === "done" ? done : open;

  const vehicles = (open.data ?? []).filter(({ now, next, between }) => driver || (tab === "now" ? now || between : next.length > 0));
  const selectedId = (chosen === undefined && driver && tab === "now" ? vehicles[0]?.vehicleId : chosen) ?? undefined;
  const ended = done.data ?? [];
  const colorOf = (vehicleId: string) => `fp-trip-${(Math.max(0, rows.findIndex(({ id }) => id === vehicleId)) % COLORS) + 1}`;
  const ways = useRouteWays(accessToken, admin && tab === "done");
  const drawn = drawnTrips(tab, vehicles, ended, selectedId).map((trip) => ({
    ...trip,
    color: colorOf(trip.step.list.vehicleId),
    driven: ways.find(({ tripRouteId }) => tripRouteId === trip.step.trip.id)?.line,
  }));
  const lines = useTripLines(accessToken, drawn.map(({ step }) => step));
  const toggle = (id: string) => setChosen(id === selectedId ? null : id);
  const order = useTripAction(accessToken, () => {});
  /** The order changes at once. The rest asks first. */
  const act = (step: TripStep, action: CardAction) =>
    action === "up" || action === "down" ? order.mutate({ step, action }) : setAsking({ step, action });

  const empty = tab === "done" ? ended.length === 0 : vehicles.length === 0;
  const nothing = driver && tab === "now" ? t.nothingToDo : t.empty[tab];
  // The only vehicle of a driver has the trip of now and the ones that wait in one card.
  const tabs = (driver ? (["now", "done"] as const) : (["now", "next", "done"] as const)).map((value) => ({
    value,
    label: driver && value === "now" ? t.toDo : t.tabs[value],
  }));

  let list;
  if (trips.isPending) list = <Loader label={t.loading} />;
  else if (!trips.data) list = <ErrorState message={t.notLoaded} onRetry={() => void trips.refetch()} />;
  else if (driver && state === "empty") list = <EmptyState icon={routeIcon} title={notAssigned}>{notAssignedText}</EmptyState>;
  else if (empty)
    list = (
      <EmptyState
        icon={routeIcon}
        title={nothing.title}
        action={canPlan && tab !== "done" ? { label: t.planTrip, onClick: () => setPlanning({ title: t.newTrip }) } : undefined}
      >
        {tab === "next" && !canPlan ? t.adminPlans : nothing.help}
      </EmptyState>
    );
  else if (tab === "done")
    list = (
      <DoneTrips
        accessToken={accessToken}
        trips={ended}
        lines={lines}
        ways={ways}
        selectedId={selectedId}
        colorOf={colorOf}
        onToggle={toggle}
        onPlan={admin ? setPlanning : undefined}
      />
    );
  else
    list = vehicles.map((vehicle) => (
      <VehicleTripsCard
        key={vehicle.vehicleId}
        accessToken={accessToken}
        vehicle={vehicle}
        color={colorOf(vehicle.vehicleId)}
        line={vehicle.now && lines?.get(vehicle.now.trip.id)}
        position={rows.find(({ id }) => id === vehicle.vehicleId)?.position ?? null}
        planned={tab === "next"}
        open={vehicle.vehicleId === selectedId}
        onToggle={() => toggle(vehicle.vehicleId)}
        actions={
          canPlan
            ? {
                run: act,
                change: admin ? (step) => setPlanning(changeStart(t.changeTrip, step)) : undefined,
                share: sharingOf(me).customer ? setSharing : undefined,
                add: () => setPlanning({ title: t.newTrip, vehicleId: vehicle.vehicleId }),
              }
            : undefined
        }
      />
    ));

  return (
    <>
      {!driver && (
        <TopBar title={title}>
          {admin && <Button type="button" onClick={() => setPlanning({ title: t.newTrip })}>{t.newTrip}</Button>}
        </TopBar>
      )}
      <MapPage
        phone={driver}
        label={title}
        view={tab}
        map={
          <TripsMap
            accessToken={accessToken}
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
          <GlassPicker label={t.show} options={tabs} value={tab} onChange={(next) => { setChosen(undefined); setTab(next); }} />
        </div>
        {Array.isArray(list) ? <ul className="fp-map-cards">{list}</ul> : list}
      </MapPage>
      {planning && <TripForm accessToken={accessToken} start={planning} byDriver={driver} onClose={() => setPlanning(null)} />}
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
