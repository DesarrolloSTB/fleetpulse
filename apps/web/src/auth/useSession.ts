import { useAuth, useAutoSignin } from "react-oidc-context";
import { phoneGpsService } from "../services/phoneGpsService";

// View model of the session: hides react-oidc-context from the views.
export type SessionStatus = "loading" | "signedOut" | "signedIn" | "error";

export interface Session {
  status: SessionStatus;
  userName: string | null;
  email: string | null;
  accessToken: string | null;
  error: string | null;
  signIn: () => void;
  changePassword: () => void;
  signOut: () => void;
}

/** The browser gives a TypeError without internet or server, and the proxy a 5xx when Keycloak is off (FTW-232). */
function signInError({ name, message }: Error): string {
  return name === "TypeError" || name === "ErrorTimeout" || /\(5\d\d\)/.test(message)
    ? "There is no connection with FleetPulse. Check your internet or try again in a few minutes."
    : `Sign in failed: ${message}`;
}

export function useSession(): Session {
  const auth = useAuth();
  // No session: go straight to the Keycloak login page, so the user clicks "Sign in" only once (FTW-136).
  useAutoSignin();
  const profile = auth.user?.profile;
  const accessToken = auth.user?.access_token;

  let status: SessionStatus = "signedOut";
  if (auth.isLoading) status = "loading";
  else if (auth.error) status = "error";
  else if (auth.isAuthenticated) status = "signedIn";

  return {
    status,
    userName: profile?.name ?? profile?.preferred_username ?? profile?.email ?? null,
    email: profile?.email ?? null,
    accessToken: accessToken ?? null,
    error: auth.error ? signInError(auth.error) : null,
    signIn: () => void auth.signinRedirect(),
    // Keycloak shows its own "Update password" page and comes back to the app (FTW-241).
    changePassword: () => void auth.signinRedirect({ extraQueryParams: { kc_action: "UPDATE_PASSWORD" } }),
    signOut: async () => {
      if (phoneGpsService.isAvailable()) await phoneGpsService.clearSession().catch(() => undefined);
      await auth.signoutRedirect();
    },
  };
}

