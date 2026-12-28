import { isTauri } from "@tauri-apps/api/core";
import type { AuthProviderProps } from "react-oidc-context";
import type { FleetConfig } from "../config/runtimeConfig";
import { savedLanguage } from "../features/shared/language";

// OIDC settings for the Keycloak public client (authorization code + PKCE S256).
// The redirect URIs must be registered in the realm: <origin>/app/callback.
export function oidcConfig(
  config: FleetConfig,
  origin: string,
  basePath: string,
  isAndroid = isTauri() && import.meta.env.TAURI_ANDROID === true,
): AuthProviderProps {
  const appUrl = `${origin}${basePath}`; // e.g. http://localhost:5173/app/
  // Linux, macOS and iOS: WebKit refuses a redirect to tauri://, so Keycloak returns to the Windows
  // address and src-tauri/src/lib.rs brings it back to the app (FTW-91).
  const returnUrl = origin === "tauri://localhost" ? `http://tauri.localhost${basePath}` : appUrl;
  return {
    authority: `${config.keycloakUrl}/realms/${config.keycloakRealm}`,
    client_id: config.keycloakClientId,
    redirect_uri: `${returnUrl}callback`,
    post_logout_redirect_uri: returnUrl,
    // The sign-in page opens with the theme of the app (FTW-294).
    extraQueryParams: { fp_theme: document.documentElement.dataset.theme ?? "light" },
    ui_locales: savedLanguage(),
    scope: isAndroid ? "openid profile email offline_access" : "openid profile email",
    // After the login, drop ?code=&state= from the address bar and go back to /app/.
    onSigninCallback: () => window.history.replaceState({}, document.title, appUrl),
  };
}
