import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { createVehicle } from "../../services/vehicleService";
import { AddVehicleForm } from "./AddVehicleForm";

vi.mock("../../services/vehicleService", () => ({ createVehicle: vi.fn() }));
const createMock = vi.mocked(createVehicle);

function fillAndSend() {
  const onClose = vi.fn();
  const client = new QueryClient();
  const invalidate = vi.spyOn(client, "invalidateQueries");
  render(
    <QueryClientProvider client={client}>
      <AddVehicleForm accessToken="t" onClose={onClose} />
    </QueryClientProvider>,
  );
  fireEvent.change(screen.getByLabelText("Plate"), { target: { value: " PBA-5678 " } });
  fireEvent.change(screen.getByLabelText("Model"), { target: { value: "Hino 500" } });
  fireEvent.change(screen.getByLabelText("IMEI of the GPS device"), { target: { value: "864512043218876" } });
  fireEvent.click(screen.getByRole("button", { name: "Add vehicle" }));
  return { onClose, invalidate };
}

describe("AddVehicleForm", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("sends the vehicle, refreshes the list and closes", async () => {
    createMock.mockResolvedValue({ plate: "PBA-5678", model: "Hino 500", device: { imei: "1", type: "GT06", ownership: "BOUGHT" } });
    const { onClose, invalidate } = fillAndSend();

    await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    expect(createMock).toHaveBeenCalledWith("t", {
      plate: "PBA-5678",
      model: "Hino 500",
      device: { imei: "864512043218876", type: "GT06", ownership: "BOUGHT" },
    });
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["vehicles"] });
  });

  it.each([
    [new ApiError(409, "IMEI_TAKEN"), "This IMEI is already registered. Check the digits on the device label."],
    [new ApiError(409, "PLATE_TAKEN"), "This plate is already registered."],
    [new ApiError(402, "PLAN_LIMIT_REACHED", { maxVehicles: 25 }), "Your plan allows 25 vehicles. Change your plan to add more."],
    [new ApiError(403, "ACCOUNT_READ_ONLY"), "Your account is read-only until the payment is made."],
    [new Error("network"), "Could not add the vehicle. Try again."],
  ])("shows the API error %#", async (error, message) => {
    createMock.mockRejectedValue(error);
    const { onClose } = fillAndSend();

    expect((await screen.findByRole("alert")).textContent).toBe(message);
    expect(onClose).not.toHaveBeenCalled();
  });

  // FTW-193: the phone can be the GPS in every plan, so the form is the same for all plans.
  it("offers the WanWay GS10G and the phone as GPS", () => {
    render(
      <QueryClientProvider client={new QueryClient()}>
        <AddVehicleForm accessToken="t" onClose={vi.fn()} />
      </QueryClientProvider>,
    );
    const select = screen.getByLabelText("GPS device");
    expect(Array.from(select.querySelectorAll("option"), (option) => option.textContent)).toEqual(["WanWay GS10G", "Phone"]);
  });

  it("shows the GPS origin as bought from FleetPulse, but not for a phone", () => {
    render(
      <QueryClientProvider client={new QueryClient()}>
        <AddVehicleForm accessToken="t" onClose={vi.fn()} />
      </QueryClientProvider>,
    );
    expect(screen.getByLabelText<HTMLInputElement>("GPS origin").value).toBe("Bought from FleetPulse");
    fireEvent.change(screen.getByLabelText("GPS device"), { target: { value: "PHONE" } });
    expect(screen.queryByLabelText("GPS origin")).toBeNull();
  });
});
