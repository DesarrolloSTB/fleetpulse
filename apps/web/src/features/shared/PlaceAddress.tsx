import { useQuery } from "@tanstack/react-query";
import { fetchAddress } from "../../services/addressService";
import { addressLabel } from "./format";

export interface PlaceAddressProps {
  accessToken: string;
  lat: number;
  lon: number;
}

/** The street and the near place of a position, such as "Avenida Amazonas · Near Parque El Ejido" (FTW-306). */
export function PlaceAddress({ accessToken, lat, lon }: PlaceAddressProps) {
  const { data, isPending } = useQuery({
    queryKey: ["address", lat, lon],
    queryFn: () => fetchAddress(accessToken, lat, lon),
    retry: false,
  });
  if (isPending) return <span>Looking for the address…</span>;
  return <span>{addressLabel(data) || "Address not available"}</span>;
}
