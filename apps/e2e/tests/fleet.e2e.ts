import { expect, test, type Page } from "@playwright/test";

const ORIGIN = "http://localhost:5173";
const REALM = `${ORIGIN}/auth/realms/fleetpulse`;

const vehicle = {
  id: "v1",
  plate: "PBA-1234",
  type: "TRUCK",
  model: "Toyota Hilux",
  device: { imei: "359710045678901", type: "GT06", ownership: "BOUGHT" },
  live: { online: true, status: "ONLINE", ignition: true, lat: -0.18, lon: -78.47, speed: 40, recordedAt: new Date().toISOString() },
};

const base64url = (value: object) => Buffer.from(JSON.stringify(value)).toString("base64url");
const idToken = [
  base64url({ alg: "none" }),
  base64url({ iss: REALM, aud: "fleetpulse-web", sub: "u1", name: "Ana Operator", iat: 1, exp: 4102444800 }),
  "",
].join(".");

// Sends one position update to the open STOMP subscription.
let sendPosition = () => {};

// Fake Keycloak, API and STOMP broker, so the flows do not depend on a running backend.
async function mockBackend(page: Page) {
  await page.route(`${REALM}/.well-known/openid-configuration`, (route) =>
    route.fulfill({
      json: {
        issuer: REALM,
        authorization_endpoint: `${REALM}/protocol/openid-connect/auth`,
        token_endpoint: `${REALM}/protocol/openid-connect/token`,
        end_session_endpoint: `${REALM}/protocol/openid-connect/logout`,
      },
    }),
  );
  // The Keycloak login page: send the browser back to the app with a code.
  await page.route(/\/protocol\/openid-connect\/auth\?/, (route) => {
    const url = new URL(route.request().url());
    const location = `${url.searchParams.get("redirect_uri")}?code=e2e&state=${url.searchParams.get("state")}`;
    return route.fulfill({ status: 302, headers: { location } });
  });
  await page.route(`${REALM}/protocol/openid-connect/token`, (route) =>
    route.fulfill({ json: { access_token: "e2e-token", id_token: idToken, token_type: "Bearer", expires_in: 300 } }),
  );
  await page.route(`${ORIGIN}/api/v1/me`, (route) =>
    route.fulfill({ json: { userId: "u1", name: "Ana Operator", role: "ACCOUNT_ADMIN", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true } }),
  );
  await page.route(`${ORIGIN}/api/v1/vehicles`, (route) => route.fulfill({ json: [vehicle] }));
  await page.route("https://tile.openstreetmap.org/**", (route) => route.abort());
  await page.routeWebSocket(`ws://localhost:5173/ws`, (ws) =>
    ws.onMessage((frame) => {
      const text = String(frame);
      if (text.startsWith("CONNECT")) ws.send("CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0");
      if (text.startsWith("SUBSCRIBE")) {
        const id = /\nid:(.+)\n/.exec(text)?.[1];
        const position = { vehicleId: "v1", time: "2026-12-10T15:01:00Z", lat: -0.19, lng: -78.48, speed: 72, online: true, movement: { moving: true, since: "2026-12-10T15:00:00Z" } };
        sendPosition = () =>
          ws.send(`MESSAGE\ndestination:/topic/vehicle.v1.position\nsubscription:${id}\nmessage-id:1\n\n${JSON.stringify(position)}\0`);
      }
    }),
  );
}

test.beforeEach(async ({ page }) => {
  await mockBackend(page);
  await page.goto("./");
});

test("login with Keycloak shows the user", async ({ page }) => {
  await expect(page.getByText("Ana Operator")).toBeVisible();
  await expect(page).toHaveURL(`${ORIGIN}/app/`);
});

test("vehicle list shows the vehicles of the API", async ({ page }) => {
  await page.getByRole("button", { name: "Vehicles" }).click();
  const row = page.getByRole("listitem").filter({ hasText: "PBA-1234" });
  await expect(row).toContainText("Toyota Hilux");
  await expect(row).toContainText("Online");
});

test("live map shows the vehicle and moves with STOMP updates", async ({ page }) => {
  const map = page.getByRole("region", { name: "Live map" });
  await expect(map.getByText("Live", { exact: true })).toBeVisible();
  // The plate is in the hover card of the marker (FTW-178). Retry: the map can still move under the mouse.
  await expect(async () => {
    await page.mouse.move(0, 0);
    await map.locator(".fp-pin-anchor").hover();
    await expect(map.getByText("PBA-1234")).toBeVisible({ timeout: 500 });
  }).toPass();
  // Retry: the list reload done on connect can land after the first update.
  await expect(async () => {
    sendPosition();
    // The marker has the speed (FTW-363), and the list has the street (FTW-366).
    await expect(map.locator(".fp-pin__state")).toHaveAttribute("data-speed", "72", { timeout: 500 });
  }).toPass();
});

test("selecting a vehicle opens its panel, and Escape closes it", async ({ page }) => {
  const list = page.getByRole("complementary", { name: "Vehicle list" });
  await list.getByRole("button", { name: /PBA-1234/ }).click();

  const panel = page.getByRole("complementary", { name: "Vehicle PBA-1234" });
  await expect(panel).toContainText("40km/h");
  await expect(panel).toContainText("Engine");

  await page.keyboard.press("Escape");
  await expect(panel).toBeHidden();
});

test("on a phone every button has space for a finger", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  const small = () =>
    page.locator("button:visible, .leaflet-bar a").evaluateAll((buttons: HTMLElement[]) =>
      buttons
        .filter((button) => Math.min(button.offsetWidth, button.offsetHeight) < 44)
        .map((button) => button.getAttribute("aria-label") ?? button.textContent),
    );
  await page.getByRole("button", { name: /PBA-1234/ }).click();
  await expect(page.getByRole("button", { name: "Close" })).toBeVisible();
  expect(await small()).toEqual([]);

  await page.getByRole("button", { name: "Vehicles", exact: true }).click();
  await page.getByRole("button", { name: "More actions for PBA-1234" }).click();
  expect(await small()).toEqual([]);

  // The panel to edit, with its buttons always on the screen (FTW-368).
  await page.getByRole("button", { name: "Edit", exact: true }).click();
  await expect(page.getByRole("button", { name: "Save" })).toBeInViewport({ ratio: 1 });
  expect(await small()).toEqual([]);
});

test("on a phone the fields have letters of 16 px, so an iPhone does not make the page bigger", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  const sizes = () =>
    page.locator("input:visible, select:visible").evaluateAll((fields) => fields.map((field) => getComputedStyle(field).fontSize));
  await expect(page.getByLabel("Signal filter")).toBeVisible();
  expect(await sizes()).toEqual(["16px", "16px"]);

  await page.getByRole("button", { name: "More" }).click();
  await page.getByRole("button", { name: "Route history" }).click();
  await expect(page.getByLabel("Day", { exact: true })).toBeVisible();
  expect(await sizes()).toEqual(["16px", "16px"]);
});

test("the filter of the live map is at least 24 px high", async ({ page }) => {
  const box = await page.getByLabel("Signal filter").boundingBox();
  expect(box?.height).toBeGreaterThanOrEqual(24);
});
