import { useAuth, useAutoSignin } from "react-oidc-context";

// View model of the session: hides react-oidc-context from the views.
export type SessionStatus = "loading" | "signedOut" | "signedIn" | "error";

export interface Session {
  status: SessionStatus;
  userName: string | null;
  accessToken: string | null;
  /** True when the Keycloak token has the ACCOUNT_ADMIN realm role (FTW-175). */
  isAdmin: boolean;
  error: string | null;
  signIn: () => void;
  signOut: () => void;
}

export function useSession(): Session {
  const auth = useAuth();
  // No session: go straight to the Keycloak login page, so the user clicks "Sign in" only once (FTW-136).
  useAutoSignin();
  const profile = auth.user?.profile;

  let status: SessionStatus = "signedOut";
  if (auth.isLoading) status = "loading";
  else if (auth.error) status = "error";
  else if (auth.isAuthenticated) status = "signedIn";

  return {
    status,
    userName: profile?.name ?? profile?.preferred_username ?? profile?.email ?? null,
    accessToken: auth.user?.access_token ?? null,
    isAdmin: hasRealmRole(auth.user?.access_token, "ACCOUNT_ADMIN"),
    error: auth.error?.message ?? null,
    signIn: () => void auth.signinRedirect(),
    signOut: () => void auth.signoutRedirect(),
  };
}

// The roles are only in the access token (realm_access.roles), not in the profile.
function hasRealmRole(accessToken: string | undefined, role: string): boolean {
  try {
    const payload = accessToken?.split(".")[1]?.replace(/-/g, "+").replace(/_/g, "/") ?? "";
    const claims = JSON.parse(atob(payload)) as { realm_access?: { roles?: string[] } };
    return claims.realm_access?.roles?.includes(role) ?? false;
  } catch {
    return false;
  }
}
