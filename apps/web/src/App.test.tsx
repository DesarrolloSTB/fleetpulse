import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Session } from "./auth/useSession";
import type { Me } from "./model/user";
import { fetchMe } from "./services/userService";
import { App } from "./App";

const session: Session = {
  status: "signedOut",
  userName: null,
  accessToken: null,
  error: null,
  signIn: vi.fn(),
  signOut: vi.fn(),
};
let current = session;
const signedIn: Session = { ...session, status: "signedIn", userName: "Ana", accessToken: "t" };
const admin: Me = { userId: "u1", name: "Ana", role: "ACCOUNT_ADMIN", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true };

vi.mock("./auth/useSession", () => ({ useSession: () => current }));
// /v1/me (FTW-180) is mocked: each test says who is signed in.
vi.mock("./services/userService", () => ({ fetchMe: vi.fn() }));
const fetchMeMock = vi.mocked(fetchMe);
// jsdom cannot draw Leaflet: the map is tested in LiveMapView.test.tsx.
vi.mock("./features/map/LiveMapView", () => ({ LiveMapView: () => null }));
vi.mock("./features/map/useLivePositions", () => ({ useLivePositions: () => false }));
vi.mock("./features/vehicles/AddVehicleForm", () => ({ AddVehicleForm: () => <form aria-label="Add vehicle" /> }));
vi.mock("./features/users/UsersPage", () => ({ UsersPage: () => <h1>Users</h1> }));
vi.mock("./features/vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ state: "empty", rows: [], retry: vi.fn() }),
}));

function renderApp(me: Me | Error = admin) {
  if (me instanceof Error) fetchMeMock.mockRejectedValue(me);
  else fetchMeMock.mockResolvedValue(me);
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <App />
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

  it.each(["loading", "signedOut"] as const)("shows only Signing in… when %s, no login card", (status) => {
    current = { ...session, status };
    renderApp();
    expect(screen.getByRole("status").textContent).toBe("Signing in…");
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("shows the Keycloak error and tries again", () => {
    current = { ...session, status: "error", error: "network" };
    renderApp();
    expect(screen.getByRole("alert").textContent).toBe("Sign in failed: network");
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
    ["admin Fleet", { role: "ACCOUNT_ADMIN", plan: "FLEET" }, "Live map", ["Live map", "Vehicles", "Users"], true],
    ["admin Business", { role: "ACCOUNT_ADMIN", plan: "BUSINESS" }, "Live map", ["Live map", "Vehicles", "Users"], true],
    ["admin Personal", { role: "ACCOUNT_ADMIN", plan: "PERSONAL" }, "Live map", ["Live map", "Vehicles"], false],
    ["vehicle owner", { role: "VEHICLE_OWNER", plan: "FLEET" }, "Live map", ["Live map", "My vehicles"], false],
    ["driver", { role: "DRIVER", plan: "FLEET" }, "My vehicle", ["My vehicle", "Account"], false],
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
    fireEvent.click(screen.getByRole("button", { name: "Dark" }));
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
    expect(await home()).toBe("Vehicles");
    expect(screen.getByRole("button", { name: "Vehicles" }).getAttribute("aria-current")).toBe("page");
  });

  it("shows Add vehicle only to the account admin and opens the form", async () => {
    current = signedIn;
    renderApp({ ...admin, role: "VEHICLE_OWNER" });
    await home();
    fireEvent.click(screen.getByRole("button", { name: "My vehicles" }));
    expect(await home()).toBe("My vehicles");
    expect(screen.queryByRole("button", { name: "Add vehicle" })).toBeNull();
    cleanup();

    renderApp();
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    fireEvent.click(screen.getByRole("button", { name: "Add vehicle" }));
    expect(screen.getByRole("form", { name: "Add vehicle" })).toBeTruthy();
  });

  it("shows the other Figma entries disabled to the admin only", async () => {
    current = signedIn;
    renderApp({ ...admin, role: "VEHICLE_OWNER" });
    await home();
    expect(screen.queryByRole("button", { name: "Alerts" })).toBeNull();
    cleanup();

    renderApp();
    await home();
    for (const name of ["Trips", "Saved routes", "Customers", "Alerts", "Route history", "Subscription"]) {
      expect((screen.getByRole("button", { name }) as HTMLButtonElement).disabled).toBe(true);
    }
  });

  it("opens Users from the menu of the account admin", async () => {
    current = signedIn;
    renderApp();
    await home();
    fireEvent.click(screen.getByRole("button", { name: "Users" }));
    expect(await home()).toBe("Users");
  });
});
