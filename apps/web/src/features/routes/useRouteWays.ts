import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { RouteWay } from "../../model/trips";
import { deleteRouteWay, fetchRouteWays, saveRouteWay } from "../../services/routeService";
import { toLine, type Line } from "../map/lines";

const KEY = ["route-ways"];

/** Outside the hook: a new function would make the lines again in each render. */
const withLines = (ways: RouteWay[]) => ways.map((way) => ({ ...way, line: toLine(way.geometry) }));

export type DrawnWay = RouteWay & { line: Line };

/** The other ways of the saved routes, also the ones that wait for the answer of the admin (FTW-335). */
export function useRouteWays(accessToken: string, enabled = true) {
  return useQuery({ queryKey: KEY, queryFn: () => fetchRouteWays(accessToken), select: withLines, enabled }).data ?? [];
}

/** With a name the way stays in its route. Without one it is deleted. */
export function useWayAnswer(accessToken: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, name }: { id: string; name?: string }) =>
      name ? saveRouteWay(accessToken, id, name) : deleteRouteWay(accessToken, id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: KEY }),
  });
}
