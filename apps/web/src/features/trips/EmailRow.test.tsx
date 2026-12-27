import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { ApiError } from "../../services/apiClient";
import { emailTripLink } from "../../services/tripService";
import { LanguageProvider } from "../shared/language";
import { EmailRow } from "./EmailRow";

vi.mock("../../services/tripService", () => ({ emailTripLink: vi.fn() }));

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const show = (hasEmail: boolean) =>
  render(
    <QueryClientProvider client={new QueryClient()}>
      <LanguageProvider>
        <EmailRow accessToken="t" tripId="t1" tripRouteId="leg1" hasEmail={hasEmail} />
      </LanguageProvider>
    </QueryClientProvider>,
  );

it("sends the link once, and says that it was just sent when it is asked again", async () => {
  vi.mocked(emailTripLink).mockResolvedValueOnce(undefined).mockRejectedValueOnce(new ApiError(409, "EMAIL_JUST_SENT"));
  show(true);
  fireEvent.click(screen.getByRole("button", { name: "Send by email" }));
  fireEvent.click(await screen.findByRole("button", { name: "Email on its way" }));
  expect((await screen.findByRole("alert")).textContent).toBe("This email was sent less than 5 minutes ago.");
  expect(emailTripLink).toHaveBeenCalledWith("t", "t1", "leg1");
});

it("says when it could not send it, and that the customer has no email", async () => {
  vi.mocked(emailTripLink).mockRejectedValue(new ApiError(500));
  show(true);
  fireEvent.click(screen.getByRole("button", { name: "Send by email" }));
  expect((await screen.findByRole("alert")).textContent).toBe("Could not send the email. Try again.");
  cleanup();
  show(false);
  expect(screen.getByText(/^This customer has no email/)).toBeTruthy();
  expect(screen.queryByRole("button")).toBeNull();
});
