import { apiPost } from "./apiClient";

/** The four numbers of the live map dashboard (FTW-44). */
export interface FleetSummary {
  vehicles: number;
  online: number;
  onTrip: number;
  activeAlerts: number;
}

const FLEET_SUMMARY = "query FleetSummary { fleetSummary { vehicles online onTrip activeAlerts } }";

/**
 * POST /v1/graphql: the same numbers the REST counters show (FTW-44 spec, section 3).
 * The endpoint is read-only; a GraphQL error rejects like any failed request, so the
 * caller keeps the last numbers on screen.
 */
export async function fetchFleetSummary(accessToken: string): Promise<FleetSummary> {
  const response = await apiPost<{ data?: { fleetSummary?: FleetSummary }; errors?: { message: string }[] }>(
    "/v1/graphql",
    accessToken,
    { query: FLEET_SUMMARY },
  );
  const summary = response.data?.fleetSummary;
  if (!summary) throw new Error(response.errors?.[0]?.message ?? "Fleet summary query failed");
  return summary;
}