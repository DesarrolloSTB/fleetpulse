import { useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import { latLng } from "leaflet";
import { fetchAddress } from "../../services/addressService";
import type { VehicleRow } from "../vehicles/vehicleRow";

/** Meters that the vehicle moves before its address is asked again. */
export const OPEN_VEHICLE = 100;
export const LISTED_VEHICLE = 1_000;
/** Farther than this, an old address would be wrong. */
const TOO_FAR = 2_000;

async function findAddress(accessToken: string, at: [number, number]) {
  const address = await fetchAddress(accessToken, ...at);
  // The map service answers one place per second. An empty answer can only mean that many were waiting.
  if (!address.street && !address.nearPlace && !address.city) throw new Error("No address yet");
  return { address, at };
}

/** Where a vehicle is, in words (FTW-366). All the places that show it share one answer, and it is asked again only after the vehicle moved. */
export function useVehicleAddress(accessToken: string, { id, position }: VehicleRow, meters = OPEN_VEHICLE, enabled = true) {
  const { data, refetch } = useQuery({
    queryKey: ["vehicle address", id],
    queryFn: () => findAddress(accessToken, position!),
    enabled: enabled && position !== null,
    staleTime: Infinity,
    retry: 3,
  });
  const [lat, lon] = position ?? [];
  const moved = data && position ? latLng(data.at).distanceTo(position) : 0;
  const ask = enabled && moved > meters;
  // One more try with each new position, never by itself: a place can have no address.
  useEffect(() => {
    if (ask) void refetch({ cancelRefetch: false });
  }, [ask, lat, lon, refetch]);
  return moved < TOO_FAR ? data?.address : undefined;
}
