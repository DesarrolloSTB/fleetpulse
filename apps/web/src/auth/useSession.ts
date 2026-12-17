import { useAuth, useAutoSignin } from "react-oidc-context";
import type { components } from "@fleetpulse/api-contract";

// View model of the session: hides react-oidc-context from the views.
export type SessionStatus = "loading" | "signedOut" | "signedIn" | "error";
export type Role = components["schemas"]["Role"];

export interface Session {
  status: SessionStatus;
  userName: string | null;
  accessToken: string | null;
  /** True when the Keycloak token has the ACCOUNT_ADMIN realm role (FTW-175). */
  isAdmin: boolean;
  /** Null while the token does not carry a FleetPulse role (FTW-178). */
  role: Role | null;
  error: string | null;
  signIn: () => void;
  signOut: () => void;
}

const ROLES: readonly Role[] = ["ACCOUNT_ADMIN", "VEHICLE_OWNER", "DRIVER"];

export function useSession(): Session {
  const auth = useAuth();
  // No session: go straight to the Keycloak login page, so the user clicks "Sign in" only once (FTW-136).
  useAutoSignin();
  const profile = auth.user?.profile;
  const accessToken = auth.user?.access_token;
  const roles = realmRoles(accessToken, profile);
  const role = ROLES.find((candidate) => roles.includes(candidate)) ?? null;

  let status: SessionStatus = "signedOut";
  if (auth.isLoading) status = "loading";
  else if (auth.error) status = "error";
  else if (auth.isAuthenticated) status = "signedIn";

  return {
    status,
    userName: profile?.name ?? profile?.preferred_username ?? profile?.email ?? null,
    accessToken: accessToken ?? null,
    isAdmin: roles.includes("ACCOUNT_ADMIN"),
    role,
    error: auth.error?.message ?? null,
    signIn: () => void auth.signinRedirect(),
    signOut: () => void auth.signoutRedirect(),
  };
}

// Realm roles live in the access token (realm_access.roles), or in the OIDC profile in tests.
function realmRoles(accessToken: string | undefined, profile: unknown): string[] {
  try {
    const payload = accessToken?.split(".")[1]?.replace(/-/g, "+").replace(/_/g, "/") ?? "";
    if (payload) {
      const claims = JSON.parse(atob(payload)) as { realm_access?: { roles?: string[] } };
      if (claims.realm_access?.roles) return claims.realm_access.roles;
    }
  } catch {
    // Non-JWT token in tests: fall back to profile.
  }
  return (profile as { realm_access?: { roles?: string[] } } | undefined)?.realm_access?.roles ?? [];
}
