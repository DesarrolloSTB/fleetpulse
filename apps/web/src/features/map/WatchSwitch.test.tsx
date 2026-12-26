import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { unwatchVehicle, watchVehicle } from "../../services/vehicleService";
import { hourLabel, timeLabel } from "../shared/format";
import { WatchSwitch } from "./WatchSwitch";

vi.mock("../../services/vehicleService");

function open(watchSince?: string) {
  const client = new QueryClient();
  const refresh = vi.spyOn(client, "invalidateQueries");
  render(
    <QueryClientProvider client={client}>
      <WatchSwitch vehicleId="v1" since={watchSince} accessToken="t" />
    </QueryClientProvider>,
  );
  return refresh;
}

const watch = () => screen.getByRole("switch") as HTMLInputElement;

describe("WatchSwitch", () => {
  afterEach(() => {
    cleanup();
    vi.resetAllMocks();
  });

  it("turns Watch on at once and then reads the vehicles again", async () => {
    let answer = () => {};
    vi.mocked(watchVehicle).mockReturnValue(new Promise((resolve) => (answer = resolve)));
    const refresh = open();
    expect(watch().checked).toBe(false);
    fireEvent.click(watch());
    await waitFor(() => expect(watch().checked).toBe(true));
    expect(refresh).not.toHaveBeenCalled();
    answer();
    await waitFor(() => expect(refresh).toHaveBeenCalledWith({ queryKey: ["vehicles"] }));
    expect(watchVehicle).toHaveBeenCalledWith("t", "v1");
  });

  it("says since when it watches, with the date when it was another day", () => {
    const today = new Date().toISOString();
    open(today);
    expect(screen.getByText(`Watching since ${hourLabel(today)}`)).toBeTruthy();
    cleanup();
    open("2026-12-01T20:42:00-05:00");
    expect(screen.getByText(`Watching since ${timeLabel("2026-12-01T20:42:00-05:00")}`)).toBeTruthy();
  });

  it("turns Watch off", async () => {
    vi.mocked(unwatchVehicle).mockResolvedValue(undefined);
    open(new Date().toISOString());
    fireEvent.click(watch());
    await waitFor(() => expect(unwatchVehicle).toHaveBeenCalledWith("t", "v1"));
  });

  it("goes back and says it when the change is not saved", async () => {
    vi.mocked(watchVehicle).mockRejectedValue(new Error("offline"));
    open();
    fireEvent.click(watch());
    expect((await screen.findByRole("alert")).textContent).toBe("Could not change Watch. Try again.");
    expect(watch().checked).toBe(false);
  });
});
