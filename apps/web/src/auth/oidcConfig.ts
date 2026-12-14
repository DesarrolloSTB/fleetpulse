import type { AuthProviderProps } from "react-oidc-context";
import type { FleetConfig } from "../config/runtimeConfig";

// OIDC settings for the Keycloak public client (authorization code + PKCE S256).
// The redirect URIs must be registered in the realm: <origin>/app/callback.
export function oidcConfig(config: FleetConfig, origin: string, basePath: string): AuthProviderProps {
  const appUrl = `${origin}${basePath}`; // e.g. http://localhost:5173/app/
  return {
    authority: `${config.keycloakUrl}/realms/${config.keycloakRealm}`,
    client_id: config.keycloakClientId,
    redirect_uri: `${appUrl}callback`,
    post_logout_redirect_uri: appUrl,
    scope: "openid profile email",
    // After the login, drop ?code=&state= from the address bar and go back to /app/.
    onSigninCallback: () => window.history.replaceState({}, document.title, appUrl),
  };
}
