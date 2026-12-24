import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { signup } from "../../services/userService";
import { SignupPage, planFrom } from "./SignupPage";
import { totals, type PlanSlug } from "./plans";

// POST /v1/signup (FTW-184) is mocked.
vi.mock("../../services/userService", () => ({ signup: vi.fn() }));
const signupMock = vi.mocked(signup);

function renderPage(plan: PlanSlug = "fleet") {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <SignupPage plan={plan} />
    </QueryClientProvider>,
  );
}

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label, { exact: false }), { target: { value } });
const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

function fillAccount() {
  type("Company name", "Acme");
  type("Full name", "Ana Torres");
  type("Email", "ana@acme.com");
  type("Password", "Secret123");
  fireEvent.click(screen.getByRole("checkbox"));
  click("Continue");
}

describe("planFrom", () => {
  it("reads the plan of the landing and refuses a missing or wrong one", () => {
    expect(planFrom("?plan=business")).toBe("business");
    expect(planFrom("")).toBeNull();
    expect(planFrom("?plan=gold")).toBeNull();
    expect(planFrom("?plan=toString")).toBeNull();
  });
});

describe("totals", () => {
  it.each([
    [10, 0, 1010, 120],
    [8, 2, 824, 112],
  ])("Fleet with %i GPS and %i phones is %i the first month and then %i", (gps, phone, firstMonth, monthly) => {
    expect(totals("fleet", gps, phone)).toEqual({ firstMonth, monthly });
  });
});

describe("SignupPage", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("step 1 shows the chosen plan, and the company name only in Fleet and Business", () => {
    renderPage("personal");
    expect(screen.getByText("Personal plan")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Change plan" }).getAttribute("href")).toBe("/#plans");
    expect(screen.queryByLabelText("Company name", { exact: false })).toBeNull();
    cleanup();
    renderPage("fleet");
    expect(screen.getByLabelText("Company name", { exact: false })).toBeTruthy();
  });

  it("step 2 asks contact phone and city only with a GPS, and stops above the plan limit", () => {
    renderPage();
    fillAccount();
    expect(screen.queryByLabelText("City")).toBeNull();
    expect(screen.getByRole("button", { name: "Continue" }).hasAttribute("disabled")).toBe(true);
    type("Vehicles with a GPS", "1");
    expect(screen.getByLabelText("City")).toBeTruthy();
    type("Vehicles with a GPS", "26");
    expect(screen.getByRole("alert").textContent).toContain("allows up to 25");
    type("Vehicles with a GPS", "101");
    expect(screen.getByRole("link", { name: "Contact us" })).toBeTruthy();
  });

  it("asks for the password rule of Keycloak", () => {
    renderPage();
    const password = screen.getByLabelText("Password", { exact: false }) as HTMLInputElement;
    for (const [value, valid] of [["secret123", false], ["SECRETXX1", false], ["Secret12", true]] as const) {
      fireEvent.change(password, { target: { value } });
      expect(password.validity.valid).toBe(valid);
    }
  });

  it("Back keeps what was typed", () => {
    renderPage();
    fillAccount();
    click("Back");
    expect((screen.getByLabelText("Email", { exact: false }) as HTMLInputElement).value).toBe("ana@acme.com");
  });

  it("step 3 shows the totals and Continue to payment creates the account once", async () => {
    signupMock.mockResolvedValue({ accountId: "a1" });
    renderPage();
    fillAccount();
    type("Vehicles with a GPS", "8");
    type("Vehicles with the phone", "2");
    type("Contact phone", "0991234567");
    type("City", "Quito");
    click("Continue");
    expect(screen.getByText("$824")).toBeTruthy();
    expect(screen.getByText("$112 / month")).toBeTruthy();
    click("Continue to payment");
    expect(await screen.findByRole("heading", { name: "Complete your payment" })).toBeTruthy();
    expect(screen.getByText("Accounts without payment are deleted after 7 days.")).toBeTruthy();
    // Sign in opens the Keycloak login (/app/) to enter with the new email and password.
    expect(screen.getByRole("link", { name: "Sign in" }).getAttribute("href")).toBe("/app/");
    expect(signupMock).toHaveBeenCalledOnce();
    expect(signupMock).toHaveBeenCalledWith({
      plan: "FLEET",
      accountName: "Acme",
      adminName: "Ana Torres",
      email: "ana@acme.com",
      password: "Secret123",
      gpsVehicles: 8,
      phoneVehicles: 2,
      contactPhone: "0991234567",
      city: "Quito",
    });
  });

  it("an email already used goes back to step 1 with Sign in", async () => {
    signupMock.mockRejectedValue(new ApiError(409, "EMAIL_TAKEN"));
    renderPage();
    fillAccount();
    type("Vehicles with the phone", "1");
    click("Continue");
    click("Continue to payment");
    const alert = await screen.findByRole("alert");
    expect(alert.textContent).toContain("already has an account");
    expect(within(alert).getByRole("link", { name: "Sign in" }).getAttribute("href")).toBe("/app/");
  });

  it("too many attempts (429) stays on the summary with its message", async () => {
    signupMock.mockRejectedValue(new ApiError(429));
    renderPage();
    fillAccount();
    type("Vehicles with the phone", "1");
    click("Continue");
    click("Continue to payment");
    expect((await screen.findByRole("alert")).textContent).toBe("Too many attempts. Wait a minute and try again.");
    expect(screen.getByRole("heading", { name: "Order summary" })).toBeTruthy();
  });
});
