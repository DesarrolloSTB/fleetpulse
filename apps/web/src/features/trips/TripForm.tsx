import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { ApiError } from "../../services/apiClient";
import { fetchCustomers } from "../../services/customerService";
import { createRoute, fetchRoutes } from "../../services/routeService";
import { planTrip } from "../../services/tripService";
import { canUse, pathTypeOf } from "../routes/pathType";
import { EMPTY_DRAFT, pathLabel, toRouteInput } from "../routes/routeDraft";
import { Dialog } from "../shared/Dialog";
import { useLanguage, useTexts, type Language } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { useVehicleList } from "../vehicles/useVehicleList";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { TRIP_TEXTS } from "./texts";
import { TripRouteFields, type TripRouteChoice } from "./TripRouteFields";
import { useOpenTrips } from "./useTrips";

/** What the form already knows when it opens. */
export interface TripStart {
  title: string;
  vehicleId?: string;
  routeId?: string | null;
  reverse?: boolean;
  customerId?: string | null;
}

export interface TripFormProps {
  accessToken: string;
  start: TripStart;
  /** The driver adds a trip to their own vehicle: no vehicles, no customers, and a new route is only for this trip (FTW-334). */
  byDriver?: boolean;
  onClose: () => void;
}

function errorMessage(error: unknown, language: Language): string {
  const t = TRIP_DIALOG_TEXTS[language];
  switch (error instanceof ApiError ? error.code : undefined) {
    case "VEHICLE_NOT_FOUND":
    case "CUSTOMER_NOT_FOUND":
    case "ROUTE_NOT_FOUND":
      return t.notFound;
    case "ROLE_NOT_ALLOWED":
      return t.notAllowed;
    case "PLAN_NOT_ALLOWED":
      return t.planNotAllowed;
    case "ACCOUNT_READ_ONLY":
      return SHARED_TEXTS[language].readOnly;
    default:
      return t.notAdded;
  }
}

/** The window opens again, empty, when the user plans another trip after this one. */
export function TripForm(props: TripFormProps) {
  const { newTrip } = useTexts(TRIP_TEXTS);
  const [again, setAgain] = useState<{ start: TripStart; added: string; times: number } | null>(null);
  return (
    <TripFields
      key={again?.times ?? 0}
      {...props}
      start={again?.start ?? props.start}
      added={again?.added}
      onAnother={(vehicleId, added) => setAgain({ start: { title: newTrip, vehicleId }, added, times: (again?.times ?? 0) + 1 })}
    />
  );
}

interface TripFieldsProps extends TripFormProps {
  /** The trip that was added before this one. */
  added?: string;
  onAnother: (vehicleId: string, added: string) => void;
}

// View: a trip is one vehicle on one route, with a customer or without one (FTW-330).
function TripFields({ accessToken, start, byDriver = false, added, onAnother, onClose }: TripFieldsProps) {
  const [language] = useLanguage();
  const t = TRIP_DIALOG_TEXTS[language];
  const queryClient = useQueryClient();
  const vehicles = useVehicleList(accessToken).data;
  const customers = useQuery({ queryKey: ["customers"], queryFn: () => fetchCustomers(accessToken), enabled: !byDriver }).data ?? [];
  const routes = useQuery({ queryKey: ["routes"], queryFn: () => fetchRoutes(accessToken) });
  const [vehicleId, setVehicleId] = useState(start.vehicleId);
  const [customerId, setCustomerId] = useState(start.customerId ?? "");
  const [another, setAnother] = useState(!!added);
  const [route, setRoute] = useState<TripRouteChoice>({ id: start.routeId ?? undefined, reverse: start.reverse ?? false, draft: EMPTY_DRAFT, listed: !byDriver, drawing: false });

  const vehicle = vehicleId ?? vehicles[0]?.id;
  const saved = routes.data ?? [];
  const pathType = pathTypeOf(vehicles.find(({ id }) => id === vehicle));
  // A route that is only for one trip is not in the list, but its trip can be repeated.
  const routeId = route.id ?? (saved.find((other) => canUse(pathType, other)) ?? saved[0])?.id;
  const drawing = route.drawing || (routes.isSuccess && !routeId);
  const drawn = drawing ? toRouteInput({ ...route.draft, type: pathType }) : null;

  const save = useMutation({
    mutationFn: async () => {
      const id = drawn ? (await createRoute(accessToken, { ...drawn, listed: route.listed })).id : routeId!;
      return planTrip(accessToken, { vehicleId: vehicle!, routes: [{ routeId: id, reverse: !drawn && route.reverse, customerId: customerId || null }] });
    },
    onSuccess: async (list) => {
      await Promise.all(["trips", "routes"].map((key) => queryClient.invalidateQueries({ queryKey: [key] })));
      if (another) onAnother(vehicle!, pathLabel(list.routes.at(-1)!));
      else onClose();
    },
  });

  const busy = useOpenTrips(accessToken).data?.find((open) => open.vehicleId === vehicle);
  const last = busy?.next.at(-1) ?? busy?.now;
  const ready = !!vehicle && (drawing ? !!drawn : !!routeId);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (ready) save.mutate();
  }

  return (
    <Dialog
      title={start.title}
      onClose={onClose}
      onSubmit={submit}
      changed={route.draft !== EMPTY_DRAFT}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {SHARED_TEXTS[language].cancel}
          </Button>
          <Button type="submit" disabled={!ready || save.isPending}>
            {TRIP_TEXTS[language].addTripShort}
          </Button>
        </>
      }
    >
      {added && <p role="status">{t.added(added)}</p>}
      {!byDriver && (
        <label>
          {t.vehicle}
          <select value={vehicle} required onChange={(event) => setVehicleId(event.target.value)}>
            {vehicles.map(({ id, plate }) => (
              <option key={id} value={id}>
                {plate}
              </option>
            ))}
          </select>
        </label>
      )}
      <p>{last ? t.goesAfter(pathLabel(last.trip)) : byDriver ? t.youStart : t.driverStarts}</p>
      <TripRouteFields accessToken={accessToken} routes={saved} routeId={routeId} pathType={pathType} canSave={!byDriver} drawing={drawing} value={route} onChange={setRoute} />
      {!byDriver && (
        <label>
          {t.customer}
          <select value={customerId} onChange={(event) => setCustomerId(event.target.value)}>
            <option value="">{t.noCustomer}</option>
            {customers.map(({ id, name }) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        </label>
      )}
      <label className="fp-panel__check">
        <input type="checkbox" checked={another} onChange={(event) => setAnother(event.target.checked)} />
        {t.another}
      </label>
      {save.isError && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(save.error, language)}
        </p>
      )}
    </Dialog>
  );
}
