import { useQuery } from "@tanstack/react-query";
import { fetchAddress } from "../../services/addressService";
import { retryLimited } from "../../services/queryClient";
import { addressLabel } from "./format";
import { useLanguage } from "./language";
import { SHARED_TEXTS } from "./texts";

export interface PlaceAddressProps {
  accessToken: string;
  lat: number;
  lon: number;
}

/** The street and the near place of a position, such as "Avenida Amazonas · Near Parque El Ejido" (FTW-306). */
export function PlaceAddress({ accessToken, lat, lon }: PlaceAddressProps) {
  const [language] = useLanguage();
  const t = SHARED_TEXTS[language];
  const { data, isPending } = useQuery({
    queryKey: ["address", lat, lon],
    queryFn: () => fetchAddress(accessToken, lat, lon),
    retry: retryLimited,
  });
  if (isPending) return <span>{t.findingAddress}</span>;
  return <span>{addressLabel(data, language) || t.noAddress}</span>;
}
