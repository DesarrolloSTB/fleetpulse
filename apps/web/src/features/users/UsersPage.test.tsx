import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { User } from "../../model/user";
import { ApiError } from "../../services/apiClient";
import { createUser, fetchUsers, resetUserPassword, updateUser } from "../../services/userService";
import { LanguageProvider } from "../shared/language";
import { UsersPage } from "./UsersPage";

vi.mock("../../services/userService", () => ({
  fetchUsers: vi.fn(),
  createUser: vi.fn(),
  updateUser: vi.fn(),
  resetUserPassword: vi.fn(),
}));
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({
    data: [
      { id: "v1", plate: "PBA-1234", type: "PICKUP", driverId: "u1" },
      { id: "v2", plate: "GYE-5521", type: "TRUCK" },
    ],
  }),
}));

const luis: User = { id: "u1", name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", phone: "+593991112222", canStopEngine: false, canShareLinks: false, canAddTrips: false, vehicleIds: ["v1"] };
const andres: User = { id: "u2", name: "Andrés Paz", email: "andres@gmail.com", role: "VEHICLE_OWNER", phone: "+593998887777", canStopEngine: false, canShareLinks: false, canAddTrips: false, vehicleIds: ["v1", "v2"] };
const mainAdmin: User = { id: "u3", name: "Maria Admin", email: "maria@fleet.ec", role: "ACCOUNT_ADMIN", phone: null, isMainAdmin: true, canStopEngine: false, canShareLinks: true, canAddTrips: false, vehicleIds: [] };

function renderPage(users: Promise<User[]>) {
  vi.mocked(fetchUsers).mockReturnValue(users);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <UsersPage accessToken="t" />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

describe("UsersPage", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
    vi.restoreAllMocks();
  });

  it("speaks Spanish, also in the form and its errors", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    renderPage(Promise.resolve([luis]));
    vi.mocked(updateUser).mockRejectedValue(new ApiError(409, "EMAIL_TAKEN"));
    fireEvent.click(await screen.findByRole("button", { name: "Editar a Luis Mena" }));
    expect(screen.getByRole("heading", { name: "Conductores 1" })).toBeTruthy();
    expect(screen.getByLabelText("Vehículo asignado")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Guardar" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Este correo ya está en uso.");
  });

  it("shows the users of each role with their vehicles", async () => {
    renderPage(Promise.resolve([mainAdmin, luis, andres, { ...luis, id: "u4", name: "Eva Ruiz", vehicleIds: [] }]));
    expect(screen.getByRole("status").textContent).toBe("Loading users…");
    expect(await screen.findByText("andres@gmail.com")).toBeTruthy();
    expect(screen.getAllByRole("heading", { level: 2 }).map((title) => title.textContent)).toEqual([
      "Drivers 2",
      "Vehicle owners 1",
      "Account admins 1",
    ]);
    const drivers = screen.getByRole("list", { name: "Drivers" }).textContent;
    expect(drivers).toContain("PBA-1234");
    expect(drivers).toContain("No vehicle");
    expect(screen.getByRole("list", { name: "Vehicle owners" }).textContent).toContain("PBA-1234GYE-5521");
    expect(screen.getByRole("list", { name: "Account admins" }).textContent).toContain("All vehicles");
  });

  it("shows the empty state", async () => {
    renderPage(Promise.resolve([]));
    expect(await screen.findByText("No users yet.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Add your first user" }));
    expect(screen.getByRole("dialog")).toBeTruthy();
  });

  it("shows the error state and tries again", async () => {
    renderPage(Promise.reject(new Error("network")));
    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the users.");
    vi.mocked(fetchUsers).mockResolvedValue([luis]);
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("luis@fleet.ec")).toBeTruthy();
  });

  it("explains that a Personal plan has no users", async () => {
    renderPage(Promise.reject(new ApiError(403, "PLAN_NOT_ALLOWED")));
    expect((await screen.findByRole("alert")).textContent).toContain("Your plan has no other users.");
  });

  it("creates a driver with a vehicle and shows the temporary password once", async () => {
    const invalidate = vi.spyOn(QueryClient.prototype, "invalidateQueries");
    vi.mocked(createUser).mockResolvedValue({ ...luis, temporaryPassword: "Tq7-mX4p" });
    renderPage(Promise.resolve([]));
    fireEvent.click(await screen.findByRole("button", { name: "Add user" }));
    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: " Luis Mena " } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: "luis@fleet.ec" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "+593991112222" } });
    fireEvent.change(screen.getByLabelText("Assigned vehicle"), { target: { value: "v1" } });
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));

    expect((await screen.findByText("Tq7-mX4p")).tagName).toBe("CODE");
    expect(createUser).toHaveBeenCalledWith("t", { name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", phone: "+593991112222", canShareLinks: true, canAddTrips: false, vehicleIds: ["v1"] });
    // Saving the user can move a vehicle to them, so the vehicle list must refresh too (FTW-177 audit).
    await vi.waitFor(() => expect(invalidate).toHaveBeenCalledWith({ queryKey: ["vehicles"] }));
    fireEvent.click(screen.getByRole("button", { name: "Done" }));
    expect(screen.queryByText("Tq7-mX4p")).toBeNull();
  });

  it("edits a user without changing the role and resets the password", async () => {
    vi.mocked(updateUser).mockResolvedValue(luis);
    vi.mocked(resetUserPassword).mockResolvedValue({ temporaryPassword: "Zx9-new" });
    renderPage(Promise.resolve([luis]));
    fireEvent.click(await screen.findByRole("button", { name: "Edit Luis Mena" }));
    expect((screen.getByLabelText(/^Role/) as HTMLSelectElement).disabled).toBe(true);

    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit user" })).toBeNull());
    expect(updateUser).toHaveBeenCalledWith("t", "u1", { name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", phone: "+593991112222", canShareLinks: false, canAddTrips: false, vehicleIds: ["v1"] });

    fireEvent.click(screen.getByRole("button", { name: "Edit Luis Mena" }));
    fireEvent.click(screen.getByRole("button", { name: "Reset password" }));
    expect(await screen.findByText("Zx9-new")).toBeTruthy();
  });

  it("lets a driver add trips only when the admin turns it on", async () => {
    vi.mocked(updateUser).mockResolvedValue(luis);
    renderPage(Promise.resolve([luis]));
    fireEvent.click(await screen.findByRole("button", { name: "Edit Luis Mena" }));
    const option = screen.getByLabelText<HTMLInputElement>("Can create and change the trips of their vehicle");
    expect(option.checked).toBe(false);
    fireEvent.click(option);
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(updateUser).toHaveBeenCalledWith("t", "u1", expect.objectContaining({ canAddTrips: true })));
  });

  it("does not offer that option for a vehicle owner", async () => {
    renderPage(Promise.resolve([andres]));
    fireEvent.click(await screen.findByRole("button", { name: "Edit Andrés Paz" }));
    expect(screen.queryByLabelText("Can create and change the trips of their vehicle")).toBeNull();
  });

  it.each([
    [true, false],
    [false, true],
  ])("shows the saved \"Can share links\" (%s) and changes it", async (saved, changed) => {
    vi.mocked(updateUser).mockResolvedValue(luis);
    renderPage(Promise.resolve([{ ...luis, canShareLinks: saved }]));
    fireEvent.click(await screen.findByRole("button", { name: "Edit Luis Mena" }));
    const option = screen.getByLabelText<HTMLInputElement>("Can share links");
    expect(option.checked).toBe(saved);

    fireEvent.click(option);
    fireEvent.click(screen.getByRole("button", { name: "Save" }));

    await vi.waitFor(() => expect(updateUser).toHaveBeenCalledWith("t", "u1", expect.objectContaining({ canShareLinks: changed })));
  });

  // FTW-193: a vehicle has one driver, so the admin sees who drives it before choosing it.
  it("shows the current driver beside each plate", async () => {
    renderPage(Promise.resolve([luis]));
    fireEvent.click(await screen.findByRole("button", { name: "Add user" }));
    const options = screen.getByLabelText("Assigned vehicle").querySelectorAll("option");
    expect(Array.from(options, (option) => option.textContent)).toEqual(["No vehicle", "PBA-1234 (Luis Mena)", "GYE-5521"]);
  });

  it("shows the API error when the email is taken", async () => {
    vi.mocked(createUser).mockRejectedValue(new ApiError(409, "EMAIL_TAKEN"));
    renderPage(Promise.resolve([]));
    fireEvent.click(await screen.findByRole("button", { name: "Add user" }));
    fireEvent.change(screen.getByLabelText("Role"), { target: { value: "VEHICLE_OWNER" } });
    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: "Ana" } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: "ana@fleet.ec" } });
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));

    expect((await screen.findByRole("alert")).textContent).toBe("This email is already used.");
    expect(createUser).toHaveBeenCalledWith("t", { name: "Ana", email: "ana@fleet.ec", role: "VEHICLE_OWNER", phone: null, canShareLinks: true, canAddTrips: false, vehicleIds: [] });
  });

  it("keeps owner phone on edit, edits an existing admin, and shows PHONE_REQUIRED error", async () => {
    vi.mocked(updateUser).mockResolvedValueOnce(andres).mockResolvedValueOnce(mainAdmin);
    vi.mocked(createUser).mockRejectedValue(new ApiError(400, "PHONE_REQUIRED"));
    renderPage(Promise.resolve([andres, mainAdmin]));

    fireEvent.click(await screen.findByRole("button", { name: "Edit Andrés Paz" }));
    expect((screen.getByLabelText("Phone") as HTMLInputElement).value).toBe("+593998887777");
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit user" })).toBeNull());
    expect(updateUser).toHaveBeenCalledWith("t", "u2", {
      name: "Andrés Paz",
      email: "andres@gmail.com",
      role: "VEHICLE_OWNER",
      phone: "+593998887777",
      canShareLinks: false,
      canAddTrips: false,
      vehicleIds: ["v1", "v2"],
    });

    fireEvent.click(screen.getByRole("button", { name: "Edit Maria Admin" }));
    expect((screen.getByLabelText(/^Role/) as HTMLSelectElement).value).toBe("ACCOUNT_ADMIN");
    expect(screen.queryByLabelText("Vehicles")).toBeNull();
    expect(screen.queryByLabelText("Can share links")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit user" })).toBeNull());
    expect(updateUser).toHaveBeenCalledWith("t", "u3", {
      name: "Maria Admin",
      email: "maria@fleet.ec",
      role: "ACCOUNT_ADMIN",
      phone: null,
      canShareLinks: true,
      canAddTrips: false,
      vehicleIds: [],
    });

    fireEvent.click(screen.getByRole("button", { name: "Add user" }));
    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: "No Phone" } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: "nophone@fleet.ec" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: " " } });
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Phone is required for a driver.");
  });
});
