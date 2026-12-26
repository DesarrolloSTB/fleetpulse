import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Trip } from "../../model/trips";
import type { ShareLink } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { createShareLink, fetchShareLinks, revokeShareLink } from "../../services/shareLinkService";
import { fetchTrips, fetchTripShareLinks } from "../../services/tripService";
import { active, second } from "../trips/tripFixtures";
import { ShareDialog } from "./ShareDialog";

vi.mock("../../services/shareLinkService", () => ({
  fetchShareLinks: vi.fn(),
  createShareLink: vi.fn(),
  revokeShareLink: vi.fn(),
}));
vi.mock("../../services/tripService", () => ({ fetchTrips: vi.fn(), fetchTripShareLinks: vi.fn() }));

const link: ShareLink = {
  id: "l1",
  token: "tok",
  kind: "VEHICLE",
  url: "https://fleetpulse.app/t/tok",
  expiresAt: "2026-12-18T10:00:00.000Z",
  revoked: false,
  customerId: null,
};

function renderDialog(links: () => Promise<ShareLink[]>, trips: Trip[] = []) {
  vi.mocked(fetchShareLinks).mockImplementation(links);
  vi.mocked(fetchTrips).mockResolvedValue(trips);
  const onClose = vi.fn();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <ShareDialog vehicleId="v1" plate="PBA-1234" accessToken="t" onClose={onClose} />
    </QueryClientProvider>,
  );
  return { onClose };
}

/** The expiresAt of the single createShareLink call. */
function createdExpiry(): Date {
  const call = vi.mocked(createShareLink).mock.calls[0];
  if (call === undefined) throw new Error("createShareLink was not called");
  return new Date(call[2].expiresAt);
}

describe("ShareDialog", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("shows the QR code of an old link again, until the link is revoked", async () => {
    vi.mocked(revokeShareLink).mockResolvedValue(undefined);
    renderDialog(() => Promise.resolve([link]));

    const item = within(await screen.findByRole("listitem"));
    expect(item.getByText(/^Ends .*2026/)).toBeTruthy();
    expect(screen.queryByRole("img")).toBeNull();

    fireEvent.click(item.getByRole("button", { name: "See QR" }));
    expect(screen.getByRole("img", { name: "QR code of the link to PBA-1234" })).toBeTruthy();

    fireEvent.click(item.getByRole("button", { name: "Revoke" }));
    await waitFor(() => expect(screen.queryByRole("img")).toBeNull());
  });

  it("opens the share menu of the system when there is one", async () => {
    const share = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, "share", { value: share, configurable: true });
    renderDialog(() => Promise.resolve([link]));

    fireEvent.click(await screen.findByRole("button", { name: "See QR" }));
    fireEvent.click(screen.getByRole("button", { name: "Share" }));
    Reflect.deleteProperty(navigator, "share");

    expect(share).toHaveBeenCalledWith({ url: link.url });
  });

  it("shows the loading state, and then the empty state without active links", async () => {
    renderDialog(() => Promise.resolve([]));

    expect(screen.getByRole("status").textContent).toBe("Loading links…");
    expect(await screen.findByText("No active links.")).toBeTruthy();
  });

  it("shows the error state and tries again", async () => {
    let calls = 0;
    renderDialog(() => (calls++ === 0 ? Promise.reject(new Error("network")) : Promise.resolve([link])));

    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the share links.");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("button", { name: "Revoke" })).toBeTruthy();
  });

  it("creates a link with the default 1 hour expiry and shows its QR and copy button", async () => {
    vi.mocked(createShareLink).mockResolvedValue(link);
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true });
    renderDialog(() => Promise.resolve([]));

    const before = Date.now();
    fireEvent.click(await screen.findByRole("button", { name: "Create link" }));

    await waitFor(() => expect(createShareLink).toHaveBeenCalledOnce());
    // One hour ahead, without pinning the clock: a slow CI must not flake the test.
    const ms = createdExpiry().getTime() - before;
    expect(ms).toBeGreaterThanOrEqual(60 * 60 * 1000);
    expect(ms).toBeLessThan(60 * 60 * 1000 + 10_000);
    expect(await screen.findByRole("img", { name: "QR code of the link to PBA-1234" })).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Copy" }));
    await waitFor(() => expect(writeText).toHaveBeenCalledWith("https://fleetpulse.app/t/tok"));
    expect(await screen.findByRole("button", { name: "Copied" })).toBeTruthy();
  });

  it("creates a link with the 24 hours expiry", async () => {
    vi.mocked(createShareLink).mockResolvedValue(link);
    renderDialog(() => Promise.resolve([]));

    const before = Date.now();
    fireEvent.click(screen.getByRole("button", { name: "24 hours" }));
    fireEvent.click(screen.getByRole("button", { name: "Create link" }));

    await waitFor(() => expect(createShareLink).toHaveBeenCalledOnce());
    const ms = createdExpiry().getTime() - before;
    expect(ms).toBeGreaterThanOrEqual(24 * 60 * 60 * 1000);
    expect(ms).toBeLessThan(24 * 60 * 60 * 1000 + 10_000);
  });

  it("creates a link with a custom date", async () => {
    vi.mocked(createShareLink).mockResolvedValue(link);
    renderDialog(() => Promise.resolve([]));

    fireEvent.click(screen.getByRole("button", { name: "Pick a date" }));
    expect(screen.getByRole("button", { name: "Create link" }).hasAttribute("disabled")).toBe(true);
    fireEvent.change(screen.getByLabelText("Expiry date"), { target: { value: "2026-12-20T18:30" } });
    fireEvent.click(screen.getByRole("button", { name: "Create link" }));

    // The input is in the time of Ecuador, on any machine timezone.
    await waitFor(() =>
      expect(createShareLink).toHaveBeenCalledWith("t", "v1", { expiresAt: "2026-12-20T23:30:00.000Z" }),
    );
  });

  it("revokes a link and refreshes the list", async () => {
    vi.mocked(revokeShareLink).mockResolvedValue(undefined);
    let calls = 0;
    const { onClose } = renderDialog(
      () => Promise.resolve(calls++ === 0 ? [link] : []),
    );

    fireEvent.click(await screen.findByRole("button", { name: "Revoke" }));

    await waitFor(() => expect(revokeShareLink).toHaveBeenCalledWith("t", "v1", "l1"));
    expect(await screen.findByText("No active links.")).toBeTruthy();
    expect(fetchShareLinks).toHaveBeenCalledTimes(2);
    expect(onClose).not.toHaveBeenCalled();
  });

  it("shows the API error and stays open when a call fails", async () => {
    vi.mocked(createShareLink).mockRejectedValue(new ApiError(403, "ACCOUNT_READ_ONLY"));
    const { onClose } = renderDialog(() => Promise.resolve([]));

    fireEvent.click(screen.getByRole("button", { name: "Create link" }));

    expect((await screen.findByRole("alert")).textContent).toContain("read-only");
    expect(onClose).not.toHaveBeenCalled();
  });

  it("offers the link of the trip first when the vehicle goes to a customer", async () => {
    const url = "https://fleetpulse.app/track/trip";
    vi.mocked(fetchTripShareLinks).mockResolvedValue([{ ...link, kind: "TRIP", url, customerId: "c1", customerName: "Ana Torres" }]);
    renderDialog(() => Promise.resolve([]), [active]);

    expect(await screen.findByRole("img", { name: "QR code of the link to Ana Torres" })).toBeTruthy();
    expect(fetchTripShareLinks).toHaveBeenCalledWith("t", "t2");
    expect(screen.getAllByRole("heading", { level: 3 }).map((title) => title.textContent)).toEqual([
      "Link for the customer of this trip",
      "Link of the vehicle",
      "Active links",
    ]);
  });

  it("only has the link of the vehicle, with its warning, when the trip has no customer", async () => {
    renderDialog(() => Promise.resolve([]), [{ ...active, routes: [{ ...second, status: "ACTIVE" }] }]);

    await waitFor(() => expect(fetchTrips).toHaveBeenCalled());
    expect(await screen.findByText("No active links.")).toBeTruthy();
    expect(screen.getByText("Shows all the movement of the vehicle until it expires.")).toBeTruthy();
    expect(fetchTripShareLinks).not.toHaveBeenCalled();
  });

  it("closes with its Close button", async () => {
    const { onClose } = renderDialog(() => Promise.resolve([]));

    fireEvent.click(await screen.findByRole("button", { name: "Close" }));

    expect(onClose).toHaveBeenCalledOnce();
  });
});