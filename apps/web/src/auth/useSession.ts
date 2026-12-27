import { useAuth, useAutoSignin } from "react-oidc-context";
import { phoneGpsService } from "../services/phoneGpsService";
import { useLanguage } from "../features/shared/language";
import { SHELL_TEXTS } from "../shell/texts";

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
function signInError({ name, message }: Error, t: typeof SHELL_TEXTS.en): string {
  return name === "TypeError" || name === "ErrorTimeout" || /\(5\d\d\)/.test(message)
    ? t.noConnection
    : t.signInFailed(message);
}

export function useSession(): Session {
  const auth = useAuth();
  const [language] = useLanguage();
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
    error: auth.error ? signInError(auth.error, SHELL_TEXTS[language]) : null,
    // The language can be another one than when the app opened.
    signIn: () => void auth.signinRedirect({ ui_locales: language }),
    // Keycloak shows its own "Update password" page and comes back to the app (FTW-241).
    changePassword: () => void auth.signinRedirect({ ui_locales: language, extraQueryParams: { kc_action: "UPDATE_PASSWORD" } }),
    signOut: async () => {
      if (phoneGpsService.isAvailable()) await phoneGpsService.clearSession().catch(() => undefined);
      await auth.signoutRedirect();
    },
  };
}

