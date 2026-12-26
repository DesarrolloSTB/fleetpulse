import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import routeIcon from "../../assets/route.svg";
import type { Trip, TripStatus } from "../../model/trips";
import { fetchCustomers } from "../../services/customerService";
import { fetchRoutes } from "../../services/routeService";
import { arriveTrip, cancelTripRoute, endTrip, fetchTrips, startTrip } from "../../services/tripService";
import { TopBar } from "../../shell/TopBar";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { placeLabel } from "../shared/format";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { useVehicleList } from "../vehicles/useVehicleList";
import { STATUS_LABELS } from "./TripItem";
import { currentRoute, errorMessage as transitionError, farWarning, nextRoute } from "./tripCard";
import { TripForm, type TripFormProps } from "./TripForm";
import { TripList, type TripAction } from "./TripList";
import { TripSharePanel } from "./TripSharePanel";

/** Title and question of the confirmation; ending a planned trip cancels it. */
function confirmation(trip: Trip, action: TripAction, position: [number, number] | null) {
  const plate = trip.vehiclePlate;
  const route = currentRoute(trip) ?? nextRoute(trip);
  const path = route && `${placeLabel(route.origin)} → ${placeLabel(route.destination)}`;
  const warning = route && farWarning(route, position);
  const far = warning ? ` ${warning}.` : "";
  if (action === "start") return { title: "Start route", message: `Start the route ${path} for ${plate}?${far}` };
  if (action === "arrive") return { title: "Mark as arrived", message: `Mark the route ${path} for ${plate} as arrived?${far}` };
  if (action === "cancelRoute") return { title: "Cancel route", message: `Cancel the route ${path} for ${plate}?` };
  if (trip.status === "PLANNED") return { title: "Cancel trip", message: `Cancel the planned trip for ${plate}?` };
  return { title: "End trip", message: `End the trip for ${plate}?` };
}

/** Arriving and canceling name the route of the question: the vehicle can already be on the next one. */
function run(accessToken: string, trip: Trip, action: TripAction) {
  if (action === "start") return startTrip(accessToken, trip.id);
  if (action === "end") return endTrip(accessToken, trip.id);
  return (action === "arrive" ? arriveTrip : cancelTripRoute)(accessToken, trip.id, currentRoute(trip)!.id);
}

// Admin screen: trips of all account vehicles, refreshed every 15 seconds (FTW-199).
export function TripsPage({ accessToken }: { accessToken: string }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<TripStatus | "">("");
  const [planning, setPlanning] = useState<(TripFormProps["start"] & { key: string }) | null>(null);
  const [confirming, setConfirming] = useState<{ trip: Trip; action: TripAction } | null>(null);
  const [sharing, setSharing] = useState<Trip | null>(null);
  const vehicles = useVehicleList(accessToken);
  const customers = useQuery({ queryKey: ["customers"], queryFn: () => fetchCustomers(accessToken) });
  const routes = useQuery({ queryKey: ["routes"], queryFn: () => fetchRoutes(accessToken) });
  const trips = useQuery({
    queryKey: ["trips", status || "all"],
    queryFn: () => fetchTrips(accessToken, status || undefined),
    refetchInterval: 15_000,
  });
  const transition = useMutation({
    mutationFn: ({ trip, action }: { trip: Trip; action: TripAction }) => run(accessToken, trip, action),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["trips"] });
      setConfirming(null);
    },
    onError: () => void trips.refetch(),
  });

  /** Each opening has its own key, so the rows of another trip never stay in the form. */
  function openForm(start: TripFormProps["start"]) {
    setPlanning({ ...start, key: crypto.randomUUID() });
  }

  const planTrip = () =>
    openForm({
      title: "Plan a trip",
      routes: (routes.data ?? []).slice(0, 1).map((route) => ({ routeId: route.id, reverse: false })),
    });

  let content;
  if (trips.isPending) {
    content = <Loader label="Loading trips…" />;
  } else if (trips.isError && !trips.data) {
    content = <ErrorState message="Could not load the trips." onRetry={() => void trips.refetch()} />;
  } else if (trips.data?.length === 0) {
    content = (
      <EmptyState
        icon={routeIcon}
        title={status ? "No trips with this status." : "No trips yet."}
        action={status ? { label: "See all trips", onClick: () => setStatus("") } : { label: "Plan your first trip", onClick: planTrip }}
      >
        {status ? "Try another status." : "Plan a trip to start tracking a delivery."}
      </EmptyState>
    );
  } else if (trips.data) {
    content = (
      <TripList
        trips={trips.data}
        vehicles={vehicles.rows}
        onAction={(trip, action) => {
          transition.reset();
          setConfirming({ trip, action });
        }}
        onForm={openForm}
        onShare={setSharing}
      />
    );
  }

  // The question closes when the vehicle changed its route while the admin was reading it.
  const changed = trips.data?.some(
    (trip) => trip.id === confirming?.trip.id && currentRoute(trip)?.id !== currentRoute(confirming.trip)?.id,
  );
  const position = vehicles.rows.find(({ id }) => id === confirming?.trip.vehicleId)?.position ?? null;
  const dialog = confirming && !changed ? confirmation(confirming.trip, confirming.action, position) : null;
  return (
    <>
      <TopBar title="Trips">
        <Button type="button" onClick={planTrip}>
          Plan a trip
        </Button>
      </TopBar>
      <div className="fp-content">
        <div className="fp-history__filters fp-filters">
          <label>
            Status
            <select
              className="fp-input"
              value={status}
              onChange={(event) => setStatus(event.target.value as TripStatus | "")}
            >
              <option value="">All statuses</option>
              {(Object.keys(STATUS_LABELS) as TripStatus[]).map((value) => (
                <option key={value} value={value}>
                  {STATUS_LABELS[value]}
                </option>
              ))}
            </select>
          </label>
        </div>
        {content}
      </div>
      {planning && (
        <TripForm
          key={planning.key}
          accessToken={accessToken}
          start={planning}
          vehicles={vehicles.data}
          customers={customers.data ?? []}
          routes={routes.data ?? []}
          onClose={() => setPlanning(null)}
        />
      )}
      {confirming && dialog && (
        <ConfirmDialog
          title={dialog.title}
          message={dialog.message}
          confirmLabel={dialog.title}
          busy={transition.isPending}
          error={transition.error ? transitionError(transition.error) : null}
          onCancel={() => setConfirming(null)}
          onConfirm={() => transition.mutate(confirming)}
        />
      )}
      {sharing && <TripSharePanel accessToken={accessToken} trip={sharing} onClose={() => setSharing(null)} />}
    </>
  );
}
