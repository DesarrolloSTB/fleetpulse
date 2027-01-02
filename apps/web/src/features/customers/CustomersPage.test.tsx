import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { menuFor } from "../../shell/menu";
import type { Me } from "../../model/user";
import type { Customer } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { createCustomer, deleteCustomer, fetchCustomers, updateCustomer } from "../../services/customerService";
import { CustomersPage } from "./CustomersPage";
import { LanguageProvider } from "../shared/language";

vi.mock("../../services/customerService", () => ({
  fetchCustomers: vi.fn(),
  createCustomer: vi.fn(),
  updateCustomer: vi.fn(),
  deleteCustomer: vi.fn(),
}));

const ana: Customer = { id: "c1", name: "Ana Pérez", email: "ana@shop.ec", phone: "+593991112222" };
const bob: Customer = { id: "c2", name: "Bob Mena" };

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <LanguageProvider>
        <CustomersPage accessToken="t" />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

const row = (name: RegExp) => within(screen.getAllByRole("listitem").find((item) => name.test(item.textContent ?? ""))!);
const openMenu = (name: string, action: string) => {
  const item = screen.getAllByRole("listitem").find((entry) => entry.textContent?.includes(name))!;
  const dots = within(item).getAllByRole("button").find((button) => (button.getAttribute("aria-label") ?? "").includes(name))!;
  fireEvent.click(dots);
  fireEvent.click(within(item).getByRole("button", { name: action, hidden: true }));
};

describe("CustomersPage", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
  });

  it("loads customers and adds, edits and deletes with one confirmation", async () => {
    vi.mocked(fetchCustomers).mockResolvedValue([ana, bob]);
    vi.mocked(createCustomer).mockResolvedValue({ id: "c3", name: "Carmen" });
    vi.mocked(updateCustomer).mockResolvedValue({ ...ana, name: "Ana P." });
    vi.mocked(deleteCustomer).mockResolvedValue(undefined);
    renderPage();
    expect(screen.getByRole("status").textContent).toBe("Loading customers…");
    expect(await screen.findByText("ana@shop.ec")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Call Ana Pérez: +593991112222" }).getAttribute("href")).toBe("tel:+593991112222");
    expect(screen.getByRole("link", { name: "Email Ana Pérez: ana@shop.ec" }).getAttribute("href")).toBe("mailto:ana@shop.ec");
    expect(row(/Bob Mena/).queryByRole("link")).toBeNull();
    fireEvent.click(row(/Bob Mena/).getByRole("button", { name: "Add phone or email" }));
    expect(screen.getByRole("dialog", { name: "Edit customer" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));

    fireEvent.click(screen.getByRole("button", { name: "New customer" }));
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: " Carmen " } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: " " } });
    fireEvent.click(screen.getByRole("button", { name: "Create customer" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "New customer" })).toBeNull());
    expect(createCustomer).toHaveBeenCalledWith("t", { name: "Carmen", email: null, phone: null });

    openMenu("Ana Pérez", "Edit");
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Ana P." } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await vi.waitFor(() => expect(screen.queryByRole("dialog", { name: "Edit customer" })).toBeNull());
    expect(updateCustomer).toHaveBeenCalledWith("t", "c1", { name: "Ana P.", email: "ana@shop.ec", phone: "+593991112222" });

    openMenu("Ana Pérez", "Delete");
    expect(deleteCustomer).not.toHaveBeenCalled();
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete customer" })).getByRole("button", { name: "Delete" }));
    await vi.waitFor(() => expect(deleteCustomer).toHaveBeenCalledWith("t", "c1"));
  });

  it("shows the empty state", async () => {
    vi.mocked(fetchCustomers).mockResolvedValue([]);
    renderPage();
    expect(await screen.findByText("No customers yet.")).toBeTruthy();
    expect(screen.getByText(/receive your loads. Then choose one in each trip/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Add your first customer" }));
    expect(screen.getByRole("dialog")).toBeTruthy();
  });

  it("retries a server error and explains CUSTOMER_NAME_TAKEN and CUSTOMER_HAS_TRIPS", async () => {
    vi.mocked(fetchCustomers).mockRejectedValueOnce(new ApiError(500)).mockResolvedValue([ana, bob]);
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the customers.");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("Bob Mena")).toBeTruthy();

    vi.mocked(createCustomer).mockRejectedValue(new ApiError(409, "CUSTOMER_NAME_TAKEN"));
    fireEvent.click(screen.getByRole("button", { name: "New customer" }));
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Ana Pérez" } });
    fireEvent.click(screen.getByRole("button", { name: "Create customer" }));
    expect((await screen.findByRole("alert")).textContent).toBe("This customer name is already used.");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));

    vi.mocked(deleteCustomer).mockRejectedValue(new ApiError(409, "CUSTOMER_HAS_TRIPS"));
    openMenu("Ana Pérez", "Delete");
    fireEvent.click(within(screen.getByRole("dialog", { name: "Delete customer" })).getByRole("button", { name: "Delete" }));
    expect((await screen.findByRole("alert")).textContent).toBe("This customer has trips and cannot be deleted.");
  });

  it.each(["PERSONAL", "DRIVER"] as const)("does not give the Customers page to %s", (role) => {
    const me: Me = { userId: "u", accountId: "a1", name: "A", role: role === "DRIVER" ? role : "ACCOUNT_ADMIN", plan: role === "DRIVER" ? "FLEET" : "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    expect(menuFor(me).map((item) => item.label)).not.toContain("Customers");
  });

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    vi.mocked(fetchCustomers).mockResolvedValue([ana, bob]);
    renderPage();
    expect(await screen.findByRole("link", { name: "Llamar a Ana Pérez: +593991112222" })).toBeTruthy();
    expect(row(/Bob Mena/).getByRole("button", { name: "Agregar teléfono o correo" })).toBeTruthy();
    vi.mocked(deleteCustomer).mockRejectedValue(new ApiError(409, "CUSTOMER_HAS_TRIPS"));
    openMenu("Ana Pérez", "Eliminar");
    const question = within(screen.getByRole("dialog", { name: "Eliminar cliente" }));
    expect(question.getByText("¿Eliminar a Ana Pérez?")).toBeTruthy();
    fireEvent.click(question.getByRole("button", { name: "Eliminar" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Este cliente tiene viajes y no se puede eliminar.");
  });
});
