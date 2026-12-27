import { afterEach, describe, expect, it, vi } from "vitest";
import type { FleetConfig } from "../config/runtimeConfig";
import { oidcConfig as buildOidcConfig } from "./oidcConfig";

const mockIsTauri = vi.hoisted(() => vi.fn(() => false));
vi.mock("@tauri-apps/api/core", () => ({ isTauri: mockIsTauri }));

// AuthProviderProps is a union type; the tests only read the OIDC settings.
type OidcSettings = {
  authority: string;
  client_id: string;
  redirect_uri: string;
  post_logout_redirect_uri?: string;
  scope?: string;
  ui_locales?: string;
};
const oidcConfig = (...args: Parameters<typeof buildOidcConfig>) => buildOidcConfig(...args) as OidcSettings;

// The same oidcConfig serves the web app (/app/) and the Tauri app (/) (FTW-46, FTW-89).
// The redirect URIs below must match the clients in infra/keycloak/realm-fleetpulse.json.
const tauriBuild: FleetConfig = {
  apiBaseUrl: "https://qa.fleetpulse.example.com/api",
  wsBaseUrl: "",
  keycloakUrl: "https://qa.fleetpulse.example.com/auth",
  keycloakRealm: "fleetpulse",
  keycloakClientId: "fleetpulse-app",
  sentryDsn: "",
  sentryEnvironment: "qa",
};

describe("oidcConfig", () => {
  afterEach(() => {
    mockIsTauri.mockReturnValue(false);
    vi.unstubAllEnvs();
  });

  it("uses /app/callback and standard scope for the web app", () => {
    const config = oidcConfig({ ...tauriBuild, keycloakClientId: "fleetpulse-web" }, "https://qa.fleetpulse.example.com", "/app/");

    expect(config.redirect_uri).toBe("https://qa.fleetpulse.example.com/app/callback");
    expect(config.post_logout_redirect_uri).toBe("https://qa.fleetpulse.example.com/app/");
    expect(config.scope).toBe("openid profile email");
  });

  it.each([
    ["Android", "https://app.fleetpulse.systems", "https://app.fleetpulse.systems"],
    ["Windows", "http://tauri.localhost", "http://tauri.localhost"],
    ["Linux, macOS and iOS", "tauri://localhost", "http://tauri.localhost"],
    ["tauri dev", "http://localhost:1420", "http://localhost:1420"],
  ])("returns to an HTTP(S) address inside Tauri on %s without offline_access on desktop", (_platform, origin, returnOrigin) => {
    mockIsTauri.mockReturnValue(true);
    const config = oidcConfig(tauriBuild, origin, "/");

    expect(config.client_id).toBe("fleetpulse-app");
    expect(config.authority).toBe("https://qa.fleetpulse.example.com/auth/realms/fleetpulse");
    expect(config.redirect_uri).toBe(`${returnOrigin}/callback`);
    expect(config.post_logout_redirect_uri).toBe(`${returnOrigin}/`);
    expect(config.scope).toBe("openid profile email");
  });

  it("opens the sign-in page in the language of the app", () => {
    expect(oidcConfig(tauriBuild, "http://tauri.localhost", "/").ui_locales).toBe("en");
    localStorage.setItem("fleetpulse-language", "es");
    expect(oidcConfig(tauriBuild, "http://tauri.localhost", "/").ui_locales).toBe("es");
    localStorage.clear();
  });

  it("requests offline_access only on Android Tauri", () => {
    const config = oidcConfig(tauriBuild, "http://tauri.localhost", "/", true);

    expect(config.scope).toBe("openid profile email offline_access");
  });
});
