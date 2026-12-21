import { useAuth, useAutoSignin } from "react-oidc-context";
import { phoneGpsService } from "../services/phoneGpsService";

// View model of the session: hides react-oidc-context from the views.
export type SessionStatus = "loading" | "signedOut" | "signedIn" | "error";

export interface Session {
  status: SessionStatus;
  userName: string | null;
  accessToken: string | null;
  error: string | null;
  signIn: () => void;
  signOut: () => void;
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
    accessToken: accessToken ?? null,
    error: auth.error?.message ?? null,
    signIn: () => void auth.signinRedirect(),
    signOut: async () => {
      if (phoneGpsService.isAvailable()) await phoneGpsService.clearSession().catch(() => undefined);
      await auth.signoutRedirect();
    },
  };
}

