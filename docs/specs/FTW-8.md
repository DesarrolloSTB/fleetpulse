# FTW-8: Keycloak Login, Roles & Security Rules

Reference: Confluence `7.1 Keycloak, roles and permission matrix` (`7405588`).

## Summary

- **Realm:** `fleetpulse` (`infra/keycloak/realm-fleetpulse.json`)
- **Clients:**
  - `fleetpulse-web` (Public, OIDC Authorization Code + PKCE `S256`)
  - `fleetpulse-backend` (Confidential / Service Account for JWT JWKS verification and Admin API user provisioning)
  - `fleetpulse-app` (Public, OIDC Authorization Code + PKCE `S256` for Tauri desktop & Android: `tauri://localhost`, `fleetpulse://auth/callback`)
- **Roles:** `ACCOUNT_ADMIN`, `VEHICLE_OWNER` (optional in Fleet/Business), `DRIVER` (with `can_stop_engine_directly` attribute, `false` by default)
- **Security rules:**
  - Password policy: minimum 8 characters + complexity + history (3)
  - Brute-force protection: 5 failures, 60s increment, 15m max lockout, 12h reset
  - Short-lived tokens: 5m access token (limits leak blast radius), 30m SSO idle with refresh token rotation (protects unattended consoles), 10h SSO max (covers a full shift)
