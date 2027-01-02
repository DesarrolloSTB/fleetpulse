import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { User } from "../../model/user";
import { ApiError } from "../../services/apiClient";
import { createUser, deleteUser, fetchUsers, resetUserPassword, updateUser } from "../../services/userService";
import { LanguageProvider } from "../shared/language";
import { UsersPage } from "./UsersPage";

vi.mock("../../services/userService", () => ({
  fetchUsers: vi.fn(),
  createUser: vi.fn(),
  deleteUser: vi.fn(),
  updateUser: vi.fn(),
  resetUserPassword: vi.fn(),
}));
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({
    data: [
      { id: "v1", plate: "PBA-1234", model: "Toyota Hilux", type: "PICKUP", driverId: "u1", ownerIds: ["u2", "u4"] },
      { id: "v2", plate: "GYE-5521", model: "Hino 500", type: "TRUCK", ownerIds: ["u4"] },
    ],
  }),
}));

const luis: User = { id: "u1", name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", phone: "+593991112222", canStopEngine: false, canShareCustomer: false, canShareLinks: false, canAddTrips: false, alsoDrives: false, vehicleIds: ["v1"] };
const andres: User = { id: "u2", name: "Andrés Paz", email: "andres@gmail.com", role: "VEHICLE_OWNER", phone: "+593998887777", canStopEngine: false, canShareLinks: false, canAddTrips: false, alsoDrives: false, vehicleIds: ["v1", "v2"] };
const mainAdmin: User = { id: "u3", name: "Maria Admin", email: "maria@fleet.ec", role: "ACCOUNT_ADMIN", phone: null, isMainAdmin: true, canStopEngine: false, canShareLinks: true, canAddTrips: false, alsoDrives: false, vehicleIds: [] };

function renderPage(users: Promise<User[]>) {
  vi.mocked(fetchUsers).mockReturnValue(users);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <UsersPage accessToken="t" userId="u9" />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

const openUserMenu = (name: string, action: string) => {
  const item = screen.getAllByRole("listitem").find((entry) => entry.textContent?.includes(name))!;
  const dots = within(item).getAllByRole("button").find((button) => (button.getAttribute("aria-label") ?? "").includes(name))!;
  fireEvent.click(dots);
  fireEvent.click(within(item).getByRole("button", { name: action, hidden: true }));
};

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
    await screen.findByText("Luis Mena");
    openUserMenu("Luis Mena", "Editar");
    expect(screen.getByRole("heading", { name: "Conductores 1" })).toBeTruthy();
    expect(screen.getByRole("radio", { name: /PBA-1234/ })).toBeTruthy();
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
    fireEvent.click(screen.getByRole("radio", { name: /PBA-1234/ }));
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));

    expect((await screen.findByText("Tq7-mX4p")).tagName).toBe("CODE");
    expect(createUser).toHaveBeenCalledWith("t", { name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", phone: "+593991112222", canShareCustomer: true, canShareLinks: true, canAddTrips: false, alsoDrives: false, vehicleIds: ["v1"] });
    // Saving the user can move a vehicle to them, so the vehicle list must refresh too (FTW-177 audit).
    await vi.waitFor(() => expect(invalidate).toHaveBeenCalledWith({ queryKey: ["vehicles"] }));
    fireEvent.click(screen.getByRole("button", { name: "Done" }));
    expect(screen.queryByText("Tq7-mX4p")).toBeNull();
  });

  it("edits a user without changing the role and resets the password", async () => {
    vi.mocked(updateUser).mockResolvedValue(luis);
    vi.mocked(resetUserPassword).mockResolvedValue({ temporaryPassword: "Zx9-new" });
    renderPage(Promise.resolve([luis]));
    await screen.findByText("Luis Mena");
    openUserMenu("Luis Mena", "Edit");
    expect(screen.queryByRole("button", { name: "Vehicle owner" })).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit user" })).toBeNull());
    expect(updateUser).toHaveBeenCalledWith("t", "u1", { name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", phone: "+593991112222", canShareCustomer: false, canShareLinks: false, canAddTrips: false, alsoDrives: false, vehicleIds: ["v1"] });

    openUserMenu("Luis Mena", "New password");
    expect(screen.getByRole("dialog", { name: "New password" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(resetUserPassword).not.toHaveBeenCalled();
    openUserMenu("Luis Mena", "New password");
    fireEvent.click(screen.getByRole("button", { name: "Create password" }));
    expect(await screen.findByText("Zx9-new")).toBeTruthy();
  });

  it("deletes a user after a question, and the list does not have them any more", async () => {
    vi.mocked(deleteUser).mockResolvedValue(undefined);
    renderPage(Promise.resolve([luis, andres]));
    await screen.findByText("Luis Mena");
    openUserMenu("Luis Mena", "Delete");
    expect(deleteUser).not.toHaveBeenCalled();

    vi.mocked(fetchUsers).mockResolvedValue([andres]);
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete user" })).getByRole("button", { name: "Delete" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(deleteUser).toHaveBeenCalledWith("t", "u1");
    expect(screen.queryByText("Luis Mena")).toBeNull();
    expect(screen.getByText("Andrés Paz")).toBeTruthy();
  });

  it.each([
    [new ApiError(409, "USER_IN_USE"), "This user is in the history of the account and cannot be deleted."],
    [new Error("network"), "Could not delete the user. Try again."],
  ])("keeps the user when the delete fails with %s", async (error, message) => {
    vi.mocked(deleteUser).mockRejectedValue(error);
    renderPage(Promise.resolve([luis]));
    await screen.findByText("Luis Mena");
    openUserMenu("Luis Mena", "Delete");
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete user" })).getByRole("button", { name: "Delete" }));
    expect((await screen.findByRole("alert")).textContent).toBe(message);
    expect(screen.getByText("luis@fleet.ec")).toBeTruthy();
  });

  it("cannot delete the main admin or the signed-in admin", async () => {
    renderPage(Promise.resolve([mainAdmin, { ...mainAdmin, id: "u9", name: "Second Admin", isMainAdmin: false }]));
    await screen.findByText("Maria Admin");
    expect(screen.getAllByText("New password")).toHaveLength(2);
    expect(screen.queryByText("Delete")).toBeNull();
  });

  it.each([
    ["DRIVER", ["Share with the customer", true], ["Share a private link", true], ["Create and change trips", false]],
    ["VEHICLE_OWNER", ["Share with the customer", false], ["Share a private link", true], ["Also drives", false]],
  ])("has the permissions of a new %s, with their first value (FTW-345)", async (role, ...expected) => {
    renderPage(Promise.resolve([]));
    fireEvent.click(await screen.findByRole("button", { name: "Add user" }));
    fireEvent.click(screen.getByRole("button", { name: role === "DRIVER" ? "Driver" : "Vehicle owner" }));

    expect(screen.getAllByRole<HTMLInputElement>("switch").map((option) => [option.getAttribute("aria-label"), option.checked])).toEqual(expected);
  });

  it.each([
    ["Share with the customer", "canShareCustomer", luis],
    ["Share a private link", "canShareLinks", luis],
    ["Create and change trips", "canAddTrips", luis],
    ["Also drives", "alsoDrives", andres],
  ] as const)("shows what is saved in \"%s\", and changes it", async (label, name, user) => {
    vi.mocked(updateUser).mockResolvedValue(user);
    renderPage(Promise.resolve([{ ...user, [name]: true }]));
    await screen.findByText(user.name);
    openUserMenu(user.name, "Edit");
    const option = screen.getByRole<HTMLInputElement>("switch", { name: label });
    expect(option.checked).toBe(true);

    fireEvent.click(option);
    fireEvent.click(screen.getByRole("button", { name: "Save" }));

    await vi.waitFor(() => expect(updateUser).toHaveBeenCalledWith("t", user.id, expect.objectContaining({ [name]: false })));
  });

  // FTW-193: a vehicle has one driver, so the admin sees who drives it before choosing it.
  it("gives two vehicles to an owner, and says who else owns each one", async () => {
    vi.mocked(createUser).mockResolvedValue({ ...andres, temporaryPassword: "Temp-2468" });
    renderPage(Promise.resolve([andres, { ...luis, id: "u4", name: "Ana", role: "VEHICLE_OWNER" }]));
    fireEvent.click(await screen.findByRole("button", { name: "Add user" }));
    fireEvent.click(screen.getByRole("button", { name: "Vehicle owner" }));
    expect(screen.getAllByRole("checkbox")).toHaveLength(2);
    expect(screen.getByText(/Toyota Hilux · also of Andrés Paz, Ana/)).toBeTruthy();
    expect(screen.getByText(/Hino 500 · also of Ana/)).toBeTruthy();

    for (const box of screen.getAllByRole("checkbox")) fireEvent.click(box);
    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: "Eva" } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: "eva@fleet.ec" } });
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));
    expect(await screen.findByText("Temp-2468")).toBeTruthy();
    expect(createUser).toHaveBeenCalledWith("t", expect.objectContaining({ vehicleIds: ["v1", "v2"] }));
  });

  it("searches users by plate", async () => {
    renderPage(Promise.resolve([luis, andres]));
    await screen.findByText("Luis Mena");
    fireEvent.change(screen.getByRole("searchbox", { name: "Search by name, email or plate" }), { target: { value: "GYE-5521" } });
    expect(screen.queryByText("Luis Mena")).toBeNull();
    expect(screen.getByText("Andrés Paz")).toBeTruthy();
  });

  it("shows the current driver beside each plate", async () => {
    renderPage(Promise.resolve([luis]));
    fireEvent.click(await screen.findByRole("button", { name: "Add user" }));
    const names = screen.getAllByRole("radio").map((option) => option.closest("label")?.textContent);
    expect(names).toEqual(["No vehicle", "PBA-1234Toyota Hilux · now of Luis Mena", "GYE-5521Hino 500"]);
  });

  it("shows the API error when the email is taken", async () => {
    vi.mocked(createUser).mockRejectedValue(new ApiError(409, "EMAIL_TAKEN"));
    renderPage(Promise.resolve([]));
    fireEvent.click(await screen.findByRole("button", { name: "Add user" }));
    fireEvent.click(screen.getByRole("button", { name: "Vehicle owner" }));
    fireEvent.change(screen.getByLabelText("Full name"), { target: { value: "Ana" } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: "ana@fleet.ec" } });
    fireEvent.click(screen.getByRole("button", { name: "Create user" }));

    expect((await screen.findByRole("alert")).textContent).toBe("This email is already used.");
    expect(createUser).toHaveBeenCalledWith("t", { name: "Ana", email: "ana@fleet.ec", role: "VEHICLE_OWNER", phone: null, canShareCustomer: false, canShareLinks: true, canAddTrips: false, alsoDrives: false, vehicleIds: [] });
  });

  it("keeps owner phone on edit, edits an existing admin, and shows PHONE_REQUIRED error", async () => {
    vi.mocked(updateUser).mockResolvedValueOnce(andres).mockResolvedValueOnce(mainAdmin);
    vi.mocked(createUser).mockRejectedValue(new ApiError(400, "PHONE_REQUIRED"));
    renderPage(Promise.resolve([andres, mainAdmin]));

    await screen.findByText("Andrés Paz");
    openUserMenu("Andrés Paz", "Edit");
    expect((screen.getByLabelText("Phone") as HTMLInputElement).value).toBe("+593998887777");
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit user" })).toBeNull());
    expect(updateUser).toHaveBeenCalledWith("t", "u2", {
      name: "Andrés Paz",
      email: "andres@gmail.com",
      role: "VEHICLE_OWNER",
      phone: "+593998887777",
      canShareCustomer: false,
      canShareLinks: false,
      canAddTrips: false,
      alsoDrives: false,
      vehicleIds: ["v1", "v2"],
    });

    openUserMenu("Maria Admin", "Edit");
    expect(screen.queryByLabelText("Vehicles")).toBeNull();
    expect(screen.queryByRole("switch")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit user" })).toBeNull());
    expect(updateUser).toHaveBeenCalledWith("t", "u3", {
      name: "Maria Admin",
      email: "maria@fleet.ec",
      role: "ACCOUNT_ADMIN",
      phone: null,
      canShareCustomer: true,
      canShareLinks: true,
      canAddTrips: false,
      alsoDrives: false,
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
