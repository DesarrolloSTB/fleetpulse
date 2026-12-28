import { useQuery } from "@tanstack/react-query";
import { useSession } from "../../auth/useSession";
import { fetchPhoneLink } from "../../services/vehicleService";

/** Whose phone is the GPS of the vehicle now: only one phone can be it (FTW-344). */
export function useLinkedPhone(vehicleId: string, enabled: boolean) {
  const { accessToken } = useSession();
  const { data, isFetching } = useQuery({
    queryKey: ["phone-link", vehicleId],
    queryFn: () => fetchPhoneLink(accessToken ?? "", vehicleId),
    enabled,
    retry: false,
  });
  // Without an answer the question is the usual one: the server still leaves only one phone.
  return { owner: isFetching ? undefined : (data?.linkedBy ?? undefined), asking: isFetching };
}
