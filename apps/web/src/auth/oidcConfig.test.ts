import { describe, expect, it } from "vitest";
import type { FleetConfig } from "../config/runtimeConfig";
import { oidcConfig as buildOidcConfig } from "./oidcConfig";

// AuthProviderProps is a union type; the tests only read the OIDC settings.
type OidcSettings = { authority: string; client_id: string; redirect_uri: string; post_logout_redirect_uri?: string };
const oidcConfig = (...args: Parameters<typeof buildOidcConfig>) => buildOidcConfig(...args) as OidcSettings;

// The same oidcConfig serves the web app (/app/) and the Tauri app (/) (FTW-46, FTW-89).
// The redirect URIs below must match the clients in infra/keycloak/realm-fleetpulse.json.
const tauriBuild: FleetConfig = {
  apiBaseUrl: "https://qa.fleetpulse.example.com/api",
  keycloakUrl: "https://qa.fleetpulse.example.com/auth",
  keycloakRealm: "fleetpulse",
  keycloakClientId: "fleetpulse-app",
  sentryDsn: "",
  sentryEnvironment: "qa",
};

describe("oidcConfig", () => {
  it("uses /app/callback for the web app", () => {
    const config = oidcConfig({ ...tauriBuild, keycloakClientId: "fleetpulse-web" }, "https://qa.fleetpulse.example.com", "/app/");

    expect(config.redirect_uri).toBe("https://qa.fleetpulse.example.com/app/callback");
    expect(config.post_logout_redirect_uri).toBe("https://qa.fleetpulse.example.com/app/");
  });

  it.each([
    ["Android", "https://app.fleetpulse.systems"],
    ["Windows", "http://tauri.localhost"],
    ["Linux and macOS", "tauri://localhost"],
    ["tauri dev", "http://localhost:1420"],
  ])("uses <origin>/callback inside Tauri on %s", (_platform, origin) => {
    const config = oidcConfig(tauriBuild, origin, "/");

    expect(config.client_id).toBe("fleetpulse-app");
    expect(config.authority).toBe("https://qa.fleetpulse.example.com/auth/realms/fleetpulse");
    expect(config.redirect_uri).toBe(`${origin}/callback`);
    expect(config.post_logout_redirect_uri).toBe(`${origin}/`);
  });
});
