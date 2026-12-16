import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import type { Session } from "./auth/useSession";
import { App } from "./App";

const session: Session = {
  status: "signedOut",
  userName: null,
  accessToken: null,
  isAdmin: false,
  role: null,
  error: null,
  signIn: vi.fn(),
  signOut: vi.fn(),
};
let current = session;

vi.mock("./auth/useSession", () => ({ useSession: () => current }));
// jsdom cannot draw Leaflet: the map is tested in LiveMapView.test.tsx.
vi.mock("./features/map/LiveMapView", () => ({ LiveMapView: () => null }));
vi.mock("./features/map/useLivePositions", () => ({ useLivePositions: () => false }));
vi.mock("./features/vehicles/AddVehicleForm", () => ({ AddVehicleForm: () => <form aria-label="Add vehicle" /> }));
vi.mock("./features/users/UsersPage", () => ({ UsersPage: () => <h1>Users</h1> }));
vi.mock("./features/vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ state: "empty", rows: [], retry: vi.fn() }),
}));

describe("App", () => {
  afterEach(cleanup);

  it.each(["loading", "signedOut"] as const)("shows only Signing in… when %s, no login card", (status) => {
    current = { ...session, status };
    render(<App />);
    expect(screen.getByRole("status").textContent).toBe("Signing in…");
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("shows the Keycloak error and tries again", () => {
    current = { ...session, status: "error", error: "network" };
    render(<App />);
    expect(screen.getByRole("alert").textContent).toBe("Sign in failed: network");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(session.signIn).toHaveBeenCalledOnce();
  });

  it("shows the user, the live map screen and logs out", () => {
    current = { ...session, status: "signedIn", userName: "Ana", accessToken: "t" };
    render(<App />);
    expect(screen.getByText("Ana")).toBeTruthy();
    expect(screen.getByRole("status").textContent).toBe("No vehicles yet.");
    fireEvent.click(screen.getByRole("button", { name: "Logout" }));
    expect(session.signOut).toHaveBeenCalledOnce();
  });

  it("moves between the Live map and Vehicles screens", () => {
    current = { ...session, status: "signedIn", userName: "Ana", accessToken: "t" };
    render(<App />);
    expect(screen.getByRole("heading", { level: 1 }).textContent).toBe("Live map");
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    expect(screen.getByRole("heading", { level: 1 }).textContent).toBe("Vehicles");
    expect(screen.getByRole("button", { name: "Vehicles" }).getAttribute("aria-current")).toBe("page");
  });

  it("shows Add vehicle only to the account admin and opens the form", () => {
    current = { ...session, status: "signedIn", userName: "Luis", accessToken: "t" };
    render(<App />);
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    expect(screen.queryByRole("button", { name: "Add vehicle" })).toBeNull();
    cleanup();

    current = { ...current, isAdmin: true };
    render(<App />);
    fireEvent.click(screen.getByRole("button", { name: "Vehicles" }));
    fireEvent.click(screen.getByRole("button", { name: "Add vehicle" }));
    expect(screen.getByRole("form", { name: "Add vehicle" })).toBeTruthy();
  });

  it("shows the Users menu only to the account admin", () => {
    current = { ...session, status: "signedIn", userName: "Luis", accessToken: "t" };
    render(<App />);
    expect(screen.queryByRole("button", { name: "Users" })).toBeNull();
    cleanup();

    current = { ...current, isAdmin: true };
    render(<App />);
    fireEvent.click(screen.getByRole("button", { name: "Users" }));
    expect(screen.getByRole("heading", { level: 1 }).textContent).toBe("Users");
  });
});
