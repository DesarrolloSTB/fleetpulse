import { afterEach, describe, expect, it, vi } from "vitest";
import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Session } from "./auth/useSession";
import type { Me } from "./model/user";
import { fetchFleetSummary } from "./services/fleetSummaryService";
import { askAssistant } from "./services/assistantService";
import { fetchMe } from "./services/userService";
import { ApiError } from "./services/apiClient";
import { restoreVehicle } from "./services/vehicleService";
import type { VehicleRow } from "./features/vehicles/vehicleRow";
import { LanguageProvider } from "./features/shared/language";
import { App } from "./App";

const session: Session = {
  status: "signedOut",
  userName: null,
  email: null,
  accessToken: null,
  error: null,
  signIn: vi.fn(),
  changePassword: vi.fn(),
  signOut: vi.fn(),
};
let current = session;
const signedIn: Session = { ...session, status: "signedIn", userName: "Ana", accessToken: "t" };
const admin: Me = { userId: "u1", accountId: "a1", name: "Ana", role: "ACCOUNT_ADMIN", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true };

vi.mock("./auth/useSession", () => ({ useSession: () => current }));
// /v1/me (FTW-180) is mocked: each test says who is signed in.
vi.mock("./services/userService", () => ({ fetchMe: vi.fn() }));
// The dashboard counters read fleetSummary through GraphQL (FTW-44).
vi.mock("./services/fleetSummaryService", () => ({
  fetchFleetSummary: vi.fn().mockResolvedValue({ vehicles: 0, online: 0, onTrip: 0, activeAlerts: 0 }),
}));
const fetchMeMock = vi.mocked(fetchMe);
let queryClient: QueryClient;
// jsdom has no screen size: these tests see the desktop menu, the phone bar is in TabBar.test.tsx.
vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
// jsdom cannot draw Leaflet: the map is tested in LiveMapView.test.tsx.
vi.mock("./features/map/LiveMapView", () => ({ LiveMapView: ({ selectedId }: { selectedId: string | null }) => selectedId && <p>Map of {selectedId}</p> }));
vi.mock("./features/welcome/CityMap", () => ({ CityMap: () => null }));
vi.mock("./features/alerts/AlertsPage", () => ({ AlertsPage: () => <p>Alert list</p> }));
vi.mock("./features/sos/SosBand", () => ({ SosBand: () => <p>Red band</p> }));
vi.mock("./features/sos/SosPhone", () => ({
  SosPhone: ({ covered, onOpen }: { covered: boolean; onOpen: (vehicleId: string) => void }) => (
    <button type="button" disabled={covered} onClick={() => onOpen("v9")}>SOS notification</button>
  ),
}));
vi.mock("./services/alertService", () => ({ fetchAlerts: vi.fn().mockResolvedValue([]), fetchAlertsBetween: vi.fn().mockResolvedValue([]) }));
const live = vi.hoisted(() => vi.fn((_token: string, _ids: string[]) => false));
vi.mock("./features/map/useLivePositions", () => ({ useLivePositions: live }));
vi.mock("./services/assistantService", () => ({ askAssistant: vi.fn() }));
vi.mock("./services/vehicleService", () => ({ restoreVehicle: vi.fn() }));
vi.mock("./features/vehicles/AddVehicleForm", () => ({ AddVehicleForm: () => <form aria-label="Add vehicle" /> }));
vi.mock("./features/users/UsersPage", () => ({ UsersPage: () => <h1>Users</h1> }));
vi.mock("./features/trips/TripsPage", () => ({ TripsPage: () => <h1>Trips</h1> }));
vi.mock("./features/routes/RoutesPage", () => ({ RoutesPage: () => <h1>Saved routes</h1> }));
vi.mock("./features/customers/CustomersPage", () => ({ CustomersPage: () => <h1>Customers</h1> }));
vi.mock("./features/subscription/SubscriptionPage", () => ({ SubscriptionPage: () => <h1>Subscription</h1> }));
vi.mock("./features/vehicles/useVehicleList", () => ({
  useVehicleList: (_token: string, state: string) => state === "ARCHIVED"
    ? { state: "ready", data: [], rows: [archivedRow], retry: vi.fn() }
    : { state: "empty", data: [], rows: [], retry: vi.fn() },
}));

const archivedRow: VehicleRow = {
  id: "v9", plate: "PBA-0009", model: "Hino", type: "TRUCK", deviceType: "WanWay GS10G", status: "offline", speed: "—",
  lastPosition: "—", position: null, ignition: null, battery: "—",
};

function renderApp(me: Me | Error = admin) {
  window.history.replaceState(null, "");
  if (me instanceof Error) fetchMeMock.mockRejectedValue(me);
  else fetchMeMock.mockResolvedValue(me);
  queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <LanguageProvider>
        <App />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

const home = async () => (await screen.findByRole("heading", { level: 1 })).textContent;
// Only the entries that open a screen; the others are in the Figma menu but disabled until their task.
const menu = () =>
  Array.from(screen.getByRole("navigation", { name: "Main" }).querySelectorAll("li button:enabled"), (item) => item.textContent);
const counters = () => screen.queryByText("online");

describe("App", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("shows the welcome of the user over the app only the first time on a phone (FTW-294)", async () => {
    vi.stubGlobal("isTauri", true);
    const { matchMedia } = window;
    window.matchMedia = (() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() })) as never;
    current = signedIn;
    renderApp();
    const welcome = await screen.findByRole("dialog", { name: "Welcome" });
    // It asks for its permission when nothing is over the app.
    const sosPhone = screen.getByText<HTMLButtonElement>("SOS notification");
    expect(sosPhone.disabled).toBe(true);
    expect(document.querySelector(".fp-app")?.hasAttribute("inert")).toBe(true);
    fireEvent.click(within(welcome).getByRole("button", { name: "Skip" }));
    fireEvent.click(within(welcome).getByRole("button", { name: "Open the live map" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull(), { timeout: 2_000 });
    expect(document.querySelector(".fp-app")?.hasAttribute("inert")).toBe(false);
    await waitFor(() => expect(sosPhone.disabled).toBe(false), { timeout: 4_000 });
    cleanup();
    renderApp();
    await waitFor(() => expect(document.querySelector(".fp-app")).not.toBeNull());
    expect(screen.queryByRole("dialog")).toBeNull();
    window.matchMedia = matchMedia;
    vi.stubGlobal("isTauri", undefined);
  });

  it.each(["loading", "signedOut"] as const)("shows only Signing in… when %s, no login card", (status) => {
    current = { ...session, status };
    renderApp();
    expect(screen.getByRole("status").textContent).toBe("Signing in…");
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("shows the Keycloak error and tries again", () => {
    current = { ...session, status: "error", error: "Sign in failed: network" };
    renderApp();
    expect(screen.getByRole("alert").textContent).toContain("Sign in failed: network");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(session.signIn).toHaveBeenCalledOnce();
  });

  it("shows an error with Logout when /v1/me fails", async () => {
    current = signedIn;
    renderApp(new Error("404"));
    expect((await screen.findByRole("alert")).textContent).toBe("Could not load your account.");
    fireEvent.click(screen.getByRole("button", { name: "Logout" }));
    expect(session.signOut).toHaveBeenCalledOnce();
  });

  it("shows the menu, the counters and the live map in Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    current = signedIn;
    renderApp();
    expect(await home()).toBe("Mapa en vivo");
    const names = Array.from(screen.getByRole("navigation", { name: "Principal" }).querySelectorAll("li button"), (item) => item.textContent);
    expect(names).toEqual(["Mapa en vivo", "Viajes", "Vehículos", "Rutas guardadas", "Clientes", "Usuarios", "Alertas", "Historial de rutas", "Suscripción", "Cuenta"]);
    expect(screen.getByText("Administrador · Fleet")).toBeTruthy();
    expect(screen.getByText("en línea")).toBeTruthy();
    expect(screen.getByText("Aún no hay vehículos.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Alertas de hoy" })).toBeTruthy();
    localStorage.removeItem("fleetpulse-language");
  });

  it("an unpaid account sees only Complete your payment and Logout (FTW-185)", async () => {
    current = signedIn;
    renderApp({ ...admin, accountStatus: "PENDING_PAYMENT" });
    expect(await screen.findByRole("heading", { name: "Complete your payment" })).toBeTruthy();
    expect(screen.queryByRole("navigation", { name: "Main" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Logout" }));
    expect(session.signOut).toHaveBeenCalledOnce();
  });

  // One row per line of the FTW-182 table: home page, menu and fleet counters.
  it.each([
    ["admin Fleet", { role: "ACCOUNT_ADMIN", plan: "FLEET" }, "Live map", ["Live map", "Trips", "Vehicles", "Saved routes", "Customers", "Users", "Alerts", "Route history", "Subscription", "Account"], true],
    ["admin Business", { role: "ACCOUNT_ADMIN", plan: "BUSINESS" }, "Live map", ["Live map", "Trips", "Vehicles", "Saved routes", "Customers", "Users", "Alerts", "Route history", "Assistant", "Subscription", "Account"], true],
    ["admin Personal", { role: "ACCOUNT_ADMIN", plan: "PERSONAL" }, "Live map", ["Live map", "Vehicles", "Alerts", "Route history", "Subscription", "Account"], false],
    ["vehicle owner", { role: "VEHICLE_OWNER", plan: "FLEET" }, "Live map", ["Live map", "Trips", "My vehicles", "Alerts", "Route history", "Account"], false],
    ["driver", { role: "DRIVER", plan: "FLEET" }, "My vehicle", ["My vehicle", "Alerts", "Account"], false],
    ["driver who can change trips", { role: "DRIVER", plan: "FLEET", canAddTrips: true }, "My vehicle", ["My vehicle", "Trips", "Alerts", "Account"], false],
  ] as const)("%s: home, menu and counters", async (_, who, title, items, withCounters) => {
    current = signedIn;
    renderApp({ ...admin, ...who });
    expect(await home()).toBe(title);
    expect(menu()).toEqual(items);
    expect(counters() !== null).toBe(withCounters);
  });

  it("shows the user with role and plan, switches the theme and logs out", async () => {
    current = signedIn;
    renderApp();
    expect(await home()).toBe("Live map");
    expect(screen.getByText("Account admin · Fleet")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "dark theme" }));
    expect(document.documentElement.dataset.theme).toBe("dark");
    expect(localStorage.getItem("fleetpulse-theme")).toBe("dark");
    fireEvent.click(screen.getByRole("button", { name: "Logout" }));
    expect(session.signOut).toHaveBeenCalledOnce();
  });

  it("moves between the Live map and Vehicles screens", async () => {
    current = signedIn;
    renderApp();
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    expect(await screen.findByRole("heading", { level: 1, name: "Vehicles" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Vehicles" }).getAttribute("aria-current")).toBe("page");
  });

  it("shows Add vehicle only to the account admin and opens the form", async () => {
    current = signedIn;
    renderApp({ ...admin, role: "VEHICLE_OWNER" });
    await home();
    fireEvent.click(screen.getByRole("button", { name: "My vehicles" }));
    expect(await screen.findByRole("heading", { level: 1, name: "My vehicles" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add vehicle" })).toBeNull();
    cleanup();

    renderApp();
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    fireEvent.click(await screen.findByRole("button", { name: "Add vehicle" }));
    expect(screen.getByRole("form", { name: "Add vehicle" })).toBeTruthy();
  });

  it("restores from the Archived filter, explains a full GPS plan and opens no live channel (FTW-203)", async () => {
    current = signedIn;
    vi.mocked(restoreVehicle).mockRejectedValueOnce(new ApiError(402, "PLAN_LIMIT_REACHED", { maxGpsVehicles: 1 }));
    renderApp();
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    fireEvent.click(await screen.findByRole("button", { name: "Archived" }));
    expect(screen.getByRole("button", { name: "Archived" }).getAttribute("aria-pressed")).toBe("true");
    expect(live).toHaveBeenLastCalledWith("t", []);
    fireEvent.click(screen.getByRole("button", { name: /^Restore/ }));
    expect((await screen.findByRole("alert")).textContent).toContain("You paid for 1 GPS vehicles");
    expect(restoreVehicle).toHaveBeenCalledWith("t", "v9");
  });

  it("opens each page of the account from the admin menu", async () => {
    current = signedIn;
    renderApp();
    await home();
    for (const name of ["Trips", "Saved routes", "Customers", "Users", "Subscription"]) {
      fireEvent.click(screen.getByRole("button", { name }));
      expect(await screen.findByRole("heading", { level: 1, name })).toBeTruthy();
    }
  });

  it("keeps the questions of the assistant after another section (FTW-235)", async () => {
    current = signedIn;
    vi.mocked(askAssistant).mockResolvedValue({ answer: "One alert", conversationId: "c1", sources: [] });
    renderApp({ ...admin, plan: "BUSINESS" });
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Assistant" }));
    fireEvent.change(await screen.findByLabelText("Your question"), { target: { value: "Any alert?" } });
    fireEvent.click(screen.getByRole("button", { name: "Send" }));
    fireEvent.click(screen.getByRole("button", { name: "Users" }));
    await screen.findByRole("heading", { level: 1, name: "Users" });
    fireEvent.click(screen.getByRole("button", { name: "Assistant" }));
    expect(await screen.findByText("One alert")).toBeTruthy();
  });

  it("opens Alerts from the live-map bell and from the driver tab", async () => {
    current = signedIn;
    renderApp();
    await home();
    const bell = screen.getByRole("button", { name: "Alerts of today" });
    // jsdom has no popover: say what the browser says when it opens.
    const list = document.getElementById(bell.getAttribute("popovertarget")!)!;
    fireEvent(list, Object.assign(new Event("toggle"), { newState: "open" }));
    fireEvent.click(within(list).getByText("See all alerts"));
    expect(await screen.findByText("Alert list")).toBeTruthy();
    cleanup();

    renderApp({ ...admin, role: "DRIVER" });
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Alerts" }));
    expect(await screen.findByText("Alert list")).toBeTruthy();
  });

  it.each([
    ["an admin", admin, true],
    ["an owner", { ...admin, role: "VEHICLE_OWNER" } as Me, true],
    ["a driver", { ...admin, role: "DRIVER" } as Me, false],
  ])("has the red band of an SOS for %s: %s (FTW-187)", async (_, who, shown) => {
    current = signedIn;
    renderApp(who);
    await home();
    expect(screen.queryByText("Red band") !== null).toBe(shown);
  });

  it.each([
    ["an admin", admin, true],
    ["an owner", { ...admin, role: "VEHICLE_OWNER" } as Me, true],
    ["a driver", { ...admin, role: "DRIVER" } as Me, false],
    ["a Personal admin", { ...admin, plan: "PERSONAL" } as Me, true],
  ])("rings with an alert for %s: %s (FTW-120, FTW-354)", async (_, who, rings) => {
    current = signedIn;
    renderApp(who);
    await home();
    expect(screen.queryByText("SOS notification") !== null).toBe(rings);
  });

  it("opens the live map from the notification of an SOS (FTW-120)", async () => {
    current = signedIn;
    renderApp();
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Users" }));
    await screen.findByRole("heading", { name: "Users" });
    await waitFor(() => expect(screen.getByText<HTMLButtonElement>("SOS notification").disabled).toBe(false), { timeout: 4_000 });
    fireEvent.click(screen.getByText("SOS notification"));
    expect(await screen.findByText("Map of v9")).toBeTruthy();
  });

  it("shows the number of open alerts on the live map", async () => {
    current = signedIn;
    vi.mocked(fetchFleetSummary).mockResolvedValue({ vehicles: 3, online: 2, onTrip: 1, activeAlerts: 1 });
    renderApp();
    await home();

    expect(await screen.findByText("1", { selector: ".fp-counter--alert strong" })).toBeTruthy();
  });

  it("shows the four counters and keeps the last numbers when a refresh fails (FTW-44)", async () => {
    current = signedIn;
    vi.mocked(fetchFleetSummary)
      .mockResolvedValueOnce({ vehicles: 4, online: 3, onTrip: 1, activeAlerts: 2 })
      .mockRejectedValueOnce(new Error("502"));
    renderApp();
    await home();

    expect(await screen.findByText("4", { selector: ".fp-counter strong" })).toBeTruthy();
    expect(screen.getByText("3", { selector: ".fp-counter--online strong" })).toBeTruthy();
    expect(screen.getByText("1", { selector: ".fp-counter--trip strong" })).toBeTruthy();
    expect(screen.getByText("2", { selector: ".fp-counter--alert strong" })).toBeTruthy();

    // The 15 s refresh fails: the last numbers stay on screen.
    await act(async () => {
      await queryClient.refetchQueries({ queryKey: ["fleetSummary"] });
    });
    expect(screen.getByText("3", { selector: ".fp-counter--online strong" })).toBeTruthy();
    expect(screen.getByText("2", { selector: ".fp-counter--alert strong" })).toBeTruthy();
  });

  it("does not ask for the counters from the list of vehicles, where nobody sees them (FTW-253)", async () => {
    current = signedIn;
    renderApp();
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    await screen.findByRole("heading", { level: 1, name: "Vehicles" });
    // React stops the counters just after it draws the new page.
    await waitFor(() => expect(queryClient.getQueryCache().findAll({ queryKey: ["fleetSummary"], type: "active" })).toHaveLength(0));

    const before = vi.mocked(fetchFleetSummary).mock.calls.length;
    await act(async () => {
      await queryClient.refetchQueries({ queryKey: ["fleetSummary"], type: "active" });
    });
    expect(vi.mocked(fetchFleetSummary).mock.calls.length).toBe(before);
  });
});
