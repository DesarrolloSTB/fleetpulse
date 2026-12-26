import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import { ApiError } from "../../services/apiClient";
import { sendSos } from "../../services/sosService";
import { SosButton } from "./SosButton";
import { sentHere } from "./useSendSos";

vi.mock("../../services/sosService", () => ({ sendSos: vi.fn() }));

const sent = { id: "a1", vehicleId: "v1", type: "SOS", startedAt: "2026-12-26T10:00:05Z" } as Alert;
// One by one: each second draws the window again and starts the next timer.
const seconds = async (count: number) => {
  await act(() => vi.advanceTimersByTimeAsync(0));
  for (let i = 0; i < count; i++) await act(() => vi.advanceTimersByTimeAsync(1_000));
};
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const call911 = () => screen.queryByRole("link", { name: "Call 911" });

function open() {
  render(<SosButton accessToken="t" vehicle={{ id: "v1", plate: "ABC-1234", position: [-0.201, -78.492] }} className="fp-sos" />);
  press("SOS");
}

describe("SosButton", () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    cleanup();
    sentHere.clear();
    vi.useRealTimers();
    vi.resetAllMocks();
  });

  it("counts 5 seconds and sends one SOS", async () => {
    vi.mocked(sendSos).mockResolvedValue(sent);
    open();
    expect(screen.getByText("5")).toBeTruthy();
    await seconds(4);
    expect(screen.getByText("1")).toBeTruthy();
    expect(sendSos).not.toHaveBeenCalled();
    await seconds(1);

    expect(sendSos).toHaveBeenCalledExactlyOnceWith("t", "v1", { clientId: expect.any(String), sentAt: expect.any(String) });
    expect(screen.getByRole("heading", { name: "SOS sent" })).toBeTruthy();
    expect(sentHere.get("v1")).toBe("a1");
    // What the driver reads out to 911.
    expect(screen.getByText("ABC-1234")).toBeTruthy();
    expect(screen.getByText("-0.20100, -78.49200")).toBeTruthy();
    expect(call911()?.getAttribute("href")).toBe("tel:911");
    press("Close");
    await seconds(0);
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("sends nothing when the person cancels the count", async () => {
    open();
    await seconds(3);
    expect(call911()).toBeNull();
    press("Cancel");
    await seconds(10);
    expect(sendSos).not.toHaveBeenCalled();
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("does not cancel with a second touch, outside the window or on Cancel in the first second", async () => {
    open();
    fireEvent.click(screen.getByRole("dialog"));
    press("Cancel");
    await seconds(1);
    expect(screen.getByText("4")).toBeTruthy();
  });

  it("says that the SOS is not sent yet, and tries again with the same clientId", async () => {
    vi.mocked(sendSos).mockRejectedValueOnce(new TypeError("Failed to fetch")).mockResolvedValueOnce(sent);
    open();
    await seconds(5);
    expect(screen.getByRole("heading", { name: "SOS not sent yet" })).toBeTruthy();
    expect(call911()).not.toBeNull();
    await seconds(5);
    expect(screen.getByRole("heading", { name: "SOS sent" })).toBeTruthy();
    const [first, second] = vi.mocked(sendSos).mock.calls;
    expect(second).toEqual(first);
  });

  it("tries again at once when the connection comes back", async () => {
    vi.mocked(sendSos).mockRejectedValueOnce(new TypeError("Failed to fetch")).mockResolvedValueOnce(sent);
    open();
    await seconds(5);
    fireEvent(window, new Event("online"));
    await seconds(0);
    expect(screen.getByRole("heading", { name: "SOS sent" })).toBeTruthy();
  });

  it("stops when the server does not accept the SOS", async () => {
    vi.mocked(sendSos).mockRejectedValue(new ApiError(403));
    open();
    await seconds(30);
    expect(sendSos).toHaveBeenCalledOnce();
    expect(screen.getByRole("heading", { name: "The SOS could not be sent" })).toBeTruthy();
    expect(sentHere.has("v1")).toBe(false);
    expect(call911()).not.toBeNull();
  });
});
