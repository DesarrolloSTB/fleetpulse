import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { searchPlaces } from "../../services/placeService";
import { retryLimited } from "../../services/queryClient";
import { useDebounced } from "../shared/useDebounced";

const LETTERS = 3;
const WAIT_MS = 400;

/** The places with a name like the text. It waits until the person stops writing, and asks for each text only once. */
export function usePlaceSearch(accessToken: string, written: string) {
  const now = written.trim();
  const text = useDebounced(now, WAIT_MS);
  const wanted = now.length >= LETTERS;
  const { data, isFetching, isError } = useQuery({
    queryKey: ["places", text.toLowerCase()],
    queryFn: () => searchPlaces(accessToken, text),
    enabled: wanted && text.length >= LETTERS,
    staleTime: Infinity,
    placeholderData: keepPreviousData,
    retry: retryLimited,
  });
  return { wanted, places: (wanted && data) || [], looking: isFetching || now !== text, failed: isError };
}
