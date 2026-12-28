import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "../../auth/useSession";
import type { Me } from "../../model/user";
import { ApiError } from "../../services/apiClient";
import { fetchEmergencyContact, saveEmergencyContact } from "../../services/emergencyContactService";
import { LanguageProvider } from "../shared/language";
import { AccountPage } from "./AccountPage";

vi.mock("../../services/emergencyContactService");
const fetchMock = vi.mocked(fetchEmergencyContact);
const saveMock = vi.mocked(saveEmergencyContact);

const session: Session = {
  status: "signedIn",
  userName: "Ana Torres",
  email: "ana@example.com",
  accessToken: "t",
  error: null,
  signIn: vi.fn(),
  changePassword: vi.fn(),
  signOut: vi.fn(),
};
const personal: Me = { userId: "u1", accountId: "a1", name: "Ana Torres", role: "ACCOUNT_ADMIN", plan: "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
const contact = { name: "Luis", phone: "0990000000", email: "luis@example.com" };

function renderPage(me: Me = personal) {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <LanguageProvider>
        <AccountPage session={session} me={me} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

describe("AccountPage", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
  });

  it("shows the user, opens the password page and logs out", async () => {
    fetchMock.mockResolvedValue(null);
    renderPage();
    expect(screen.getByText("ana@example.com")).toBeTruthy();
    expect(screen.getByText("Account admin")).toBeTruthy();
    expect(screen.getByText("Personal plan")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Change password" }));
    expect(session.changePassword).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(session.signOut).toHaveBeenCalledOnce();
  });

  it.each([
    ["a fleet admin", { plan: "FLEET" }],
    ["a vehicle owner", { role: "VEHICLE_OWNER" }],
    ["a driver", { role: "DRIVER" }],
  ] as const)("has no emergency contact for %s", (_, over) => {
    renderPage({ ...personal, ...over });
    expect(screen.getByRole("button", { name: "Log out" })).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("changes the language at once and keeps it", () => {
    renderPage({ ...personal, plan: "FLEET" });
    fireEvent.click(screen.getByRole("button", { name: "Español" }));
    expect(screen.getByRole("heading", { name: "Cuenta" })).toBeTruthy();
    expect(screen.getByText("Administrador")).toBeTruthy();
    expect(screen.getByText("Plan Fleet")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Cambiar contraseña" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Español" }).getAttribute("aria-pressed")).toBe("true");
    expect(localStorage.getItem("fleetpulse-language")).toBe("es");
  });

  it("saves the emergency contact of a Personal account", async () => {
    fetchMock.mockResolvedValue(null);
    saveMock.mockResolvedValue(contact);
    renderPage();
    fireEvent.change(await screen.findByLabelText("Name"), { target: { value: " Luis " } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: contact.phone } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: contact.email } });
    fireEvent.submit(screen.getByRole("form", { name: "Emergency contact" }));
    expect(await screen.findByText("Emergency contact saved.")).toBeTruthy();
    expect(saveMock).toHaveBeenCalledExactlyOnceWith("t", contact);
  });

  it("shows the saved contact, and the error when a change fails", async () => {
    fetchMock.mockResolvedValue(contact);
    saveMock.mockRejectedValue(new ApiError(500));
    renderPage();
    expect(await screen.findByDisplayValue("Luis")).toBeTruthy();
    fireEvent.submit(screen.getByRole("form", { name: "Emergency contact" }));
    expect((await screen.findByRole("alert")).textContent).toContain("Could not save");
  });

  it("tries again when the contact does not load", async () => {
    fetchMock.mockRejectedValueOnce(new ApiError(500)).mockResolvedValue(contact);
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Try again" }));
    expect(await screen.findByDisplayValue("Luis")).toBeTruthy();
  });
});
