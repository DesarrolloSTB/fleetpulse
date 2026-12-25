import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { CalculationType, LineString, Place, RouteCalculation, RouteRequest, SavedRouteInput } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { calculateRoute, createRoute } from "../../services/routeService";
import { placeLabel } from "../shared/format";
import { Dialog } from "../shared/Dialog";
import { CALCULATION_LABELS as TYPES } from "./calculationLabels";
import { RoutePickerMap } from "./RoutePickerMap";

function toLatLngs(geometry: LineString): [number, number][] {
  return (geometry.coordinates ?? []).map((pair): [number, number] => [pair[1] ?? 0, pair[0] ?? 0]);
}

function calculationError(error: unknown): string {
  return error instanceof ApiError && error.status === 422
    ? "There is no route between these places."
    : "Could not calculate the route. Try again.";
}

interface Calculation {
  requested: CalculationType;
  result: RouteCalculation;
  origin: Place;
  destination: Place;
}

export interface RouteFormProps {
  accessToken: string;
  onClose: () => void;
}

export function RouteForm({ accessToken, onClose }: RouteFormProps) {
  const queryClient = useQueryClient();
  const [type, setType] = useState<CalculationType>("TRUCK");
  const [origin, setOrigin] = useState<Place | null>(null);
  const [destination, setDestination] = useState<Place | null>(null);
  const [lastCalculation, setCalculated] = useState<Calculation | null>(null);
  const calculated = lastCalculation?.origin === origin && lastCalculation.destination === destination && lastCalculation.requested === type ? lastCalculation : null;
  const calculate = useMutation({
    mutationFn: (request: RouteRequest) => calculateRoute(accessToken, request),
    onSuccess: (result, request) => setCalculated({ requested: request.calculationType, result, origin: request.origin, destination: request.destination }),
  });
  const save = useMutation({
    mutationFn: (input: SavedRouteInput) => createRoute(accessToken, input),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["routes"] });
      onClose();
    },
  });

  function pick(lat: number, lon: number) {
    setCalculated(null);
    // The first tap sets the origin, the second the destination; another tap starts over.
    if (origin === null || destination !== null) {
      setOrigin({ lat, lon });
      setDestination(null);
    } else {
      setDestination({ lat, lon });
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!calculated) return;
    const name = String(new FormData(event.currentTarget).get("name") ?? "").trim();
    save.mutate({
      name,
      origin: calculated.origin,
      destination: calculated.destination,
      calculationType: calculated.result.calculationType,
    });
  }

  const error = calculate.error ?? save.error;
  const fallback = calculated && calculated.result.calculationType !== calculated.requested;
  return (
    <Dialog
      title="New route"
      onClose={onClose}
      onSubmit={submit}
      changed={origin !== null}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          {/* One main button: first the route is calculated, then it is saved. */}
          {calculated ? (
            <Button type="submit" disabled={save.isPending}>
              Save route
            </Button>
          ) : (
            <Button
              type="button"
              disabled={!origin || !destination || calculate.isPending}
              onClick={() => {
                if (origin && destination) calculate.mutate({ origin, destination, calculationType: type });
              }}
            >
              Calculate
            </Button>
          )}
        </>
      }
    >
      <label>
        Route name
        <input name="name" required maxLength={120} />
      </label>
      <label>
        Calculation type
        <select value={type} onChange={(event) => { setType(event.target.value as CalculationType); setCalculated(null); }}>
          {(Object.keys(TYPES) as CalculationType[]).map((value) => (
            <option key={value} value={value}>
              {TYPES[value]}
            </option>
          ))}
        </select>
      </label>
      <RoutePickerMap
        origin={origin}
        destination={destination}
        line={calculated ? toLatLngs(calculated.result.geometry) : []}
        onPick={pick}
      />
      {calculated && (
        <div role="status">
          <p>
            {calculated.result.distanceKm.toFixed(1)} km · {calculated.result.durationMin.toFixed(0)} min
          </p>
          {fallback && (
            <p>
              The server used {TYPES[calculated.result.calculationType]} instead of {TYPES[calculated.requested]}.
            </p>
          )}
        </div>
      )}
      {error && (
        <p className="fp-panel__error" role="alert">
          {error === calculate.error ? calculationError(error) : "Could not save the route. Try again."}
        </p>
      )}
      <div className="fp-route-places">
        <p>
          Origin: <span>{placeLabel(origin)}</span>
        </p>
        <Button type="button" variant="secondary" disabled={!origin} onClick={() => { setOrigin(null); setDestination(null); setCalculated(null); }}>
          Clear origin
        </Button>
        <p>
          Destination: <span>{placeLabel(destination)}</span>
        </p>
        <Button type="button" variant="secondary" disabled={!destination} onClick={() => { setDestination(null); setCalculated(null); }}>
          Clear destination
        </Button>
      </div>
    </Dialog>
  );
}
