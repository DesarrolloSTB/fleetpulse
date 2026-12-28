# Keycloak 26 Operations & Secret Rotation (FTW-41)

Source of truth: Confluence `7.1 Keycloak, roles and permission matrix` (FTW-8) and `6.2 AWS cloud infrastructure and environments` (FTW-28).

## Realm configuration

The production-ready realm definition lives in `infra/keycloak/realm-fleetpulse.json`:

- **Realm:** `fleetpulse`
- **Roles:** `ACCOUNT_ADMIN`, `VEHICLE_OWNER`, `DRIVER`, `SCHEDULER` (internal scheduler service account only)
- **Driver permission attribute:** `can_stop_engine_directly` (boolean, default `false`, mapped into access/ID tokens via `oidc-usermodel-attribute-mapper`)
- **Clients:**
  - `fleetpulse-web` — public, Authorization Code + PKCE (`S256`), redirects for local (`http://localhost:5173/app/callback`), QA (`https://qa.<domain>/app/callback`) and PROD (`https://<domain>/app/callback`). The fleet app is served under `/app/` (FTW-46, FTW-47)
  - `fleetpulse-backend` — confidential service account (`KEYCLOAK_BACKEND_SECRET` injected via `${KEYCLOAK_BACKEND_SECRET}`)
  - `fleetpulse-scheduler` — confidential service account (`KEYCLOAK_SCHEDULER_SECRET` injected via `${KEYCLOAK_SCHEDULER_SECRET}`), client credentials only, `SCHEDULER` realm role
  - `fleetpulse-app` — public, Authorization Code + PKCE (`S256`) for Tauri desktop & Android (`http://tauri.localhost/callback` on desktop, `https://app.fleetpulse.systems/callback` on Android; Linux, macOS and iOS open the first one as `tauri://localhost/callback`, `http://localhost:1420/callback` for `pnpm desktop:dev`, `fleetpulse://auth/callback`). Existing QA and PROD realms need these URIs added once by hand: see [tauri.md](tauri.md) section 7 (FTW-89)
  - `fleetpulse-postman` — public, Authorization Code + PKCE (`S256`) for the shared Postman workspace (`https://oauth.pstmn.io/v1/callback`, `https://oauth.pstmn.io/v1/browser-callback`)
- **Security rules:**
  - `passwordPolicy`: min 8 characters, upper/lower/digit, not username, password history 3
  - `bruteForceProtected`: max 5 failures, 60s increment, 15m max lockout, 12h reset
  - Short-lived tokens: Access Token `300s` (5m), SSO Idle `1800s` (30m), SSO Max `36000s` (10h), refresh token rotation enabled (`revokeRefreshToken: true`, `refreshTokenMaxReuse: 0`)
- **User profile (FTW-303):** `infra/keycloak/profile/user-profile.json` is the default of Keycloak with an optional last
  name, because FleetPulse has one name for each user. Keycloak reads it at each start
  (`KC_SPI_USER_PROFILE_DECLARATIVE_USER_PROFILE_CONFIG_FILE` in the compose files), so it also works in a realm that
  already exists. Do not press Save in **Realm settings -> User profile** of the console: Keycloak would keep that copy in
  the database and stop reading the file
- **Sign-in theme (FTW-338):** a browser keeps the files of the theme for 30 days, so their addresses end with a version.
  After a change in `infra/keycloak/themes/fleetpulse`, Infra CI fails and says which value to write in
  `LOGIN_THEME_VERSION` (`infra/compose.aws.yaml`) and, for a picture, in `fleetpulse.css`. The new value also makes the
  deploy create the Keycloak container again, because the old one keeps copies of the theme. `docker restart` is not enough
- **No static users or `admin123`:** bootstrap admin uses `KC_BOOTSTRAP_ADMIN_PASSWORD` only; application users are never stored in `realm-fleetpulse.json`.

## QA / Production Compose configuration

In `infra/compose.qa.yaml` and `infra/compose.prod.yaml`, the `keycloak` service runs `start --import-realm` with the read-only realm mount so `realm-fleetpulse.json` is imported on the first start in QA and PROD using `PUBLIC_HOSTNAME`:

```yaml
  keycloak:
    image: quay.io/keycloak/keycloak:26.0.8
    command: ["start", "--import-realm", "--health-enabled=true"]
    environment:
      KC_BOOTSTRAP_ADMIN_USERNAME: ${KEYCLOAK_ADMIN:-admin}
      KC_BOOTSTRAP_ADMIN_PASSWORD: ${KEYCLOAK_ADMIN_PASSWORD}
      KEYCLOAK_BACKEND_SECRET: ${KEYCLOAK_BACKEND_SECRET}
      PUBLIC_HOSTNAME: ${PUBLIC_HOSTNAME}
    volumes:
      - ./keycloak:/opt/keycloak/data/import:ro
```

## Rotating secrets on the server (FTW-41 checklist)

1. Generate new high-entropy random values (`openssl rand -base64 32`) in AWS Secrets Manager for:
   - `KEYCLOAK_ADMIN_PASSWORD` (and remove any temporary bootstrap `admin` password if rotated via Admin Console)
   - `KEYCLOAK_BACKEND_SECRET` (update both Keycloak client credentials for `fleetpulse-backend` and `core-api` / `api-gateway` secret env)
2. Never commit `infra/.env` or plaintext secrets to Git; `infra/.env.example` keeps `change-me` placeholders only.
3. Update the `fleetpulse-backend` client secret in Keycloak Admin Console (`Clients -> fleetpulse-backend -> Credentials -> Regenerate`) or re-import with the new `KEYCLOAK_BACKEND_SECRET` environment variable.
4. Restart `keycloak`, `api-gateway`, and `core-api` (`docker compose -f infra/compose.<env>.yaml up -d`) and verify OIDC discovery (`GET ${KEYCLOAK_PUBLIC_URL}/realms/fleetpulse/.well-known/openid-configuration`).

## Exporting the realm cleanly

To export updates made in Keycloak without leaking users or secrets:

```bash
docker exec fleetpulse-keycloak /opt/keycloak/bin/kc.sh export \
  --realm fleetpulse \
  --file /tmp/realm-fleetpulse.json \
  --users skip
docker cp fleetpulse-keycloak:/tmp/realm-fleetpulse.json infra/keycloak/realm-fleetpulse.json
```

After exporting, verify that `fleetpulse-backend.secret` is replaced with `${KEYCLOAK_BACKEND_SECRET}` and that no `users` block or plaintext secrets appear in the diff before committing.

## Audience of the tokens (FTW-211)

API Gateway accepts a token only if its `aud` has the client ID. The realm file has the mapper, but a realm that already
exists does not get it. In QA and PROD, `fleetpulse-sync` adds it to `fleetpulse-web` and `fleetpulse-app` when a new
replica starts. In local, recreate the volumes, or add it in the console: **Clients -> the client -> Client scopes ->
`<client>-dedicated` -> Add mapper -> By configuration -> Audience**, with **Included Client Audience** = the client ID
and only **Add to access token** ON.

## One-time manual client creation in QA and PROD (`fleetpulse-postman`)

Keycloak's `--import-realm` skips realms that already exist in the database, so adding `fleetpulse-postman` to `infra/keycloak/realm-fleetpulse.json` only applies to fresh realms. In existing QA and PROD environments, create the client once in the Keycloak Admin Console under the `fleetpulse` realm:

1. Go to **Clients -> Create client**.
2. Set **Client type** to `OpenID Connect` and **Client ID** to `fleetpulse-postman`.
3. Under **Capability config**, keep **Client authentication** OFF (public client), enable **Standard flow** only, and leave **Direct access grants**, **Implicit flow**, and **Service accounts roles** OFF.
4. Under **Login settings**, set **Valid redirect URIs** to:
   - `https://oauth.pstmn.io/v1/callback`
   - `https://oauth.pstmn.io/v1/browser-callback`
   and **Web origins** to `https://oauth.pstmn.io`.
5. Save, then open **Advanced** and set **Proof Key for Code Exchange Code Challenge Method** to `S256`.

## One-time manual setup in QA and PROD (`SCHEDULER` role and `fleetpulse-scheduler`)

Keycloak's `--import-realm` skips realms that already exist in the database, so in existing QA and PROD environments perform these steps once in the Keycloak Admin Console under the `fleetpulse` realm:

1. Go to **Realm roles -> Create role**, set **Role name** to `SCHEDULER`, and save.
2. Go to **Clients -> Create client**, set **Client type** to `OpenID Connect` and **Client ID** to `fleetpulse-scheduler`.
3. Under **Capability config**, turn **Client authentication** ON, enable **Service accounts roles** only (turn **Standard flow**, **Direct access grants**, and **Implicit flow** OFF), and save.
4. Open the **Service accounts roles** tab of `fleetpulse-scheduler`, click **Assign role -> Filter by realm roles**, and assign `SCHEDULER`.
5. Open the **Client scopes** tab of `fleetpulse-scheduler` -> click `fleetpulse-scheduler-dedicated` -> **Scope** tab -> turn **Full scope allowed** OFF -> **Assign role -> Filter by realm roles** -> assign `SCHEDULER` (so `SCHEDULER` is emitted in `realm_access.roles`).
6. Make the client secret equal to `KEYCLOAK_SCHEDULER_SECRET` in SSM Parameter Store (`/fleetpulse/<env>/env/`), as `user_data.sh.tftpl` does for the backend client: `kcadm.sh update clients/<id> -r fleetpulse -s "secret=$KEYCLOAK_SCHEDULER_SECRET"`.
