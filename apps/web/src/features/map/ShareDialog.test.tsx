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
  arrivalPlace: null,
  createdByName: "Admin A",
  mine: true,
};

const both = { customer: true, personal: true };

function renderDialog(links: () => Promise<ShareLink[]>, trips: Trip[] = [], canShare = both) {
  vi.mocked(fetchShareLinks).mockImplementation(links);
  vi.mocked(fetchTrips).mockResolvedValue(trips);
  const onClose = vi.fn();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <ShareDialog vehicleId="v1" plate="PBA-1234" canShare={canShare} accessToken="t" onClose={onClose} />
    </QueryClientProvider>,
  );
  return { onClose };
}

/** The expiresAt of the single createShareLink call. */
function createdExpiry(): Date {
  const call = vi.mocked(createShareLink).mock.calls[0];
  if (call === undefined) throw new Error("createShareLink was not called");
  return new Date(call[2].expiresAt!);
}

const create = () => screen.getByRole<HTMLButtonElement>("button", { name: "Create link" });

async function pressCreate() {
  await waitFor(() => expect(create().disabled).toBe(false));
  fireEvent.click(create());
}

describe("ShareDialog", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("opens with the QR code of an active link, and shows the others on demand", async () => {
    renderDialog(() => Promise.resolve([link, { ...link, id: "l2", url: "https://fleetpulse.app/t/other", expiresAt: "2026-12-19T10:00:00.000Z" }]));

    expect((await screen.findByRole("img", { name: "QR code of the link to PBA-1234" })).parentElement!.textContent).toMatch(/Ends .*18.*2026/);
    const other = within(screen.getByRole("listitem"));
    fireEvent.click(other.getByRole("button", { name: "See QR" }));
    expect(screen.getByRole("img").parentElement!.textContent).toMatch(/Ends .*19.*2026/);
    expect(screen.getByRole("listitem").textContent).toMatch(/18.*2026/);
  });

  it("opens the share menu of the system when there is one", async () => {
    const share = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, "share", { value: share, configurable: true });
    renderDialog(() => Promise.resolve([link]));

    fireEvent.click(await screen.findByRole("button", { name: "Send" }));
    Reflect.deleteProperty(navigator, "share");

    expect(share).toHaveBeenCalledWith({ url: link.url });
  });

  it("shows the loading state, and then only how to create one without active links", async () => {
    renderDialog(() => Promise.resolve([]));

    expect(screen.getByRole("status").textContent).toBe("Loading links…");
    await waitFor(() => expect(create().disabled).toBe(false));
    expect(screen.queryByRole("status")).toBeNull();
    expect(screen.queryByRole("img")).toBeNull();
  });

  it("shows the error state and tries again", async () => {
    let calls = 0;
    renderDialog(() => (calls++ === 0 ? Promise.reject(new Error("network")) : Promise.resolve([link])));

    expect((await screen.findByRole("alert")).textContent).toContain("Could not load the share links.");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("button", { name: "Remove link" })).toBeTruthy();
  });

  it("creates a link that ends on the arrival when the vehicle has a trip (FTW-346)", async () => {
    vi.mocked(createShareLink).mockResolvedValue({ ...link, arrivalPlace: "Guayaquil" });
    renderDialog(() => Promise.resolve([]), [active], { customer: false, personal: true });

    expect((await screen.findByRole("button", { name: "Arrival" })).getAttribute("aria-pressed")).toBe("true");
    await pressCreate();

    await waitFor(() => expect(createShareLink).toHaveBeenCalledWith("t", "v1", { untilArrival: true }));
    expect(await screen.findByText("Ends on the arrival in Guayaquil")).toBeTruthy();
    expect(screen.getByText("You created it")).toBeTruthy();
  });

  it("says who created each link, and that the trip already ended (FTW-346)", async () => {
    vi.mocked(createShareLink).mockRejectedValue(new ApiError(409, "NO_OPEN_TRIP"));
    renderDialog(() => Promise.resolve([{ ...link, mine: false }, { ...link, id: "l2", arrivalPlace: "", mine: false, createdByName: "Carlos" }]), [active], { customer: false, personal: true });

    expect(await screen.findByText("Created by Admin A")).toBeTruthy();
    expect(screen.getByRole("listitem").textContent).toContain("Ends on the arrivalCreated by Carlos");
    await pressCreate();
    expect((await screen.findByRole("alert")).textContent).toBe("The vehicle has no trip now. Choose a time.");
  });

  it("creates a link with the default 1 hour expiry and shows its QR and copy button", async () => {
    vi.mocked(createShareLink).mockResolvedValue(link);
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true });
    renderDialog(() => Promise.resolve([]));

    const before = Date.now();
    await pressCreate();

    await waitFor(() => expect(createShareLink).toHaveBeenCalledOnce());
    // One hour ahead, without pinning the clock: a slow CI must not flake the test.
    const ms = createdExpiry().getTime() - before;
    expect(ms).toBeGreaterThanOrEqual(60 * 60 * 1000);
    expect(ms).toBeLessThan(60 * 60 * 1000 + 10_000);
    expect(await screen.findByRole("img", { name: "QR code of the link to PBA-1234" })).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Copy link" }));
    await waitFor(() => expect(writeText).toHaveBeenCalledWith("https://fleetpulse.app/t/tok"));
    expect(await screen.findByRole("button", { name: "Copied" })).toBeTruthy();
  });

  it("creates a link of 24 hours", async () => {
    vi.mocked(createShareLink).mockResolvedValue(link);
    renderDialog(() => Promise.resolve([]));

    const before = Date.now();
    fireEvent.click(screen.getByRole("button", { name: "24 h" }));
    await pressCreate();

    await waitFor(() => expect(createShareLink).toHaveBeenCalledOnce());
    const ms = createdExpiry().getTime() - before;
    expect(ms).toBeGreaterThanOrEqual(24 * 60 * 60 * 1000);
    expect(ms).toBeLessThan(24 * 60 * 60 * 1000 + 10_000);
  });

  it("creates a link with a custom date", async () => {
    vi.mocked(createShareLink).mockResolvedValue(link);
    renderDialog(() => Promise.resolve([]));

    fireEvent.click(screen.getByRole("button", { name: "Date" }));
    await waitFor(() => expect(screen.queryByRole("status")).toBeNull());
    expect(create().disabled).toBe(true);
    fireEvent.change(screen.getByLabelText("Expiry date"), { target: { value: "2026-12-20T18:30" } });
    await pressCreate();

    // The input is in the time of Ecuador, on any machine timezone.
    await waitFor(() =>
      expect(createShareLink).toHaveBeenCalledWith("t", "v1", { expiresAt: "2026-12-20T23:30:00.000Z" }),
    );
  });

  it("removes a link, and the window stays open", async () => {
    vi.mocked(revokeShareLink).mockResolvedValue(undefined);
    const { onClose } = renderDialog(() => Promise.resolve([link]));

    fireEvent.click(await screen.findByRole("button", { name: "Remove link" }));

    await waitFor(() => expect(revokeShareLink).toHaveBeenCalledWith("t", "v1", "l1"));
    await waitFor(() => expect(screen.queryByRole("img")).toBeNull());
    expect(onClose).not.toHaveBeenCalled();
  });

  it("shows the API error and stays open when a call fails", async () => {
    vi.mocked(createShareLink).mockRejectedValue(new ApiError(403, "ACCOUNT_READ_ONLY"));
    const { onClose } = renderDialog(() => Promise.resolve([]));

    await pressCreate();

    expect((await screen.findByRole("alert")).textContent).toContain("read-only");
    expect(onClose).not.toHaveBeenCalled();
  });

  it("opens with the link of the trip when the vehicle goes to a customer, and has the vehicle in the other tab", async () => {
    const url = "https://fleetpulse.app/track/trip";
    vi.mocked(fetchTripShareLinks).mockResolvedValue([{ ...link, kind: "TRIP", url, customerId: "c1", customerName: "Ana Torres" }]);
    renderDialog(() => Promise.resolve([link]), [active]);

    expect(await screen.findByRole("img", { name: "QR code of the link to Ana Torres" })).toBeTruthy();
    expect(fetchTripShareLinks).toHaveBeenCalledWith("t", "t2");
    expect(screen.getByText(/^For the customer. Shows only this trip/)).toBeTruthy();
    expect(screen.getByText(/It ends alone one day after the arrival\.$/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Remove link" })).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Private" }));
    expect(await screen.findByRole("img", { name: "QR code of the link to PBA-1234" })).toBeTruthy();
    expect(screen.queryByText(/For the customer/)).toBeNull();
  });

  it("only has the link of the vehicle when the trip has no customer", async () => {
    renderDialog(() => Promise.resolve([]), [{ ...active, routes: [{ ...second, status: "ACTIVE" }] }]);

    await waitFor(() => expect(fetchTrips).toHaveBeenCalled());
    expect(screen.getByText(/^For the person you choose/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Customer" })).toBeNull();
    expect(fetchTripShareLinks).not.toHaveBeenCalled();
  });

  it("shows only the link that the user can send (FTW-345)", async () => {
    vi.mocked(fetchTripShareLinks).mockResolvedValue([{ ...link, kind: "TRIP", customerId: "c1", customerName: "Ana Torres" }]);
    renderDialog(() => Promise.resolve([link]), [active], { customer: true, personal: false });
    expect(await screen.findByRole("img", { name: "QR code of the link to Ana Torres" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Private" })).toBeNull();
    cleanup();

    renderDialog(() => Promise.resolve([link]), [active], { customer: false, personal: true });
    expect(await screen.findByRole("img", { name: "QR code of the link to PBA-1234" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Customer" })).toBeNull();
  });

  it("says that there is no trip to share", async () => {
    renderDialog(() => Promise.resolve([]), [], { customer: true, personal: false });

    expect(await screen.findByText("This vehicle has no trip with a customer now.")).toBeTruthy();
    expect(fetchShareLinks).not.toHaveBeenCalled();
  });

  it("closes with its Close button", async () => {
    const { onClose } = renderDialog(() => Promise.resolve([]));

    fireEvent.click(await screen.findByRole("button", { name: "Close" }));

    expect(onClose).toHaveBeenCalledOnce();
  });
});