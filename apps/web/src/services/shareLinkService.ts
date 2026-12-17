import type { ShareLink, ShareLinkInput } from "../model/vehicle";
import { apiDelete, apiGet, apiPost } from "./apiClient";

// Vehicle share links of FTW-179, used by the share dialog of FTW-181.
// Only the account admin manages every vehicle; a driver or owner needs canShareLinks.

/** GET /api/v1/vehicles/{vehicleId}/share-links: the active links (not revoked, not expired). */
export function fetchShareLinks(accessToken: string, vehicleId: string): Promise<ShareLink[]> {
  return apiGet<ShareLink[]>(`/v1/vehicles/${vehicleId}/share-links`, accessToken);
}

/** POST /api/v1/vehicles/{vehicleId}/share-links: a new link with the chosen expiry. */
export function createShareLink(accessToken: string, vehicleId: string, input: ShareLinkInput): Promise<ShareLink> {
  return apiPost<ShareLink>(`/v1/vehicles/${vehicleId}/share-links`, accessToken, input);
}

/** DELETE /api/v1/vehicles/{vehicleId}/share-links/{linkId}: revokes the link. */
export function revokeShareLink(accessToken: string, vehicleId: string, linkId: string): Promise<void> {
  return apiDelete<void>(`/v1/vehicles/${vehicleId}/share-links/${linkId}`, accessToken);
}