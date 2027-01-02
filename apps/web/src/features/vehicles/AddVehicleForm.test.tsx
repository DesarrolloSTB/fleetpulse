import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import type { Vehicle } from "../../model/vehicle";
import { createVehicle, updateVehicle } from "../../services/vehicleService";
import { fetchUsers } from "../../services/userService";
import { AddVehicleForm } from "./AddVehicleForm";
import { LanguageProvider } from "../shared/language";

vi.mock("../../services/vehicleService", () => ({
  createVehicle: vi.fn(),
  updateVehicle: vi.fn(),
}));
vi.mock("../../services/userService", () => ({ fetchUsers: vi.fn() }));
const createMock = vi.mocked(createVehicle);
const updateMock = vi.mocked(updateVehicle);

function renderForm(vehicle?: Vehicle, withPeople = false) {
  const onClose = vi.fn();
  const client = new QueryClient();
  const invalidate = vi.spyOn(client, "invalidateQueries");
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <AddVehicleForm accessToken="t" vehicle={vehicle} withPeople={withPeople} onClose={onClose} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
  return { onClose, invalidate };
}

function fillAndSend(imei = "864512043218876") {
  const result = renderForm();
  fireEvent.change(screen.getByLabelText("Plate"), { target: { value: " PBA-5678 " } });
  fireEvent.click(screen.getByRole("radio", { name: "Truck" }));
  fireEvent.change(screen.getByLabelText("Model"), { target: { value: "Hino 500" } });
  fireEvent.change(screen.getByLabelText("IMEI"), { target: { value: imei } });
  fireEvent.click(screen.getByRole("button", { name: "Add vehicle" }));
  return result;
}

describe("AddVehicleForm", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
  });

  it("sends the vehicle, refreshes the list and closes", async () => {
    createMock.mockResolvedValue({ plate: "PBA-5678", type: "TRUCK", model: "Hino 500", device: { imei: "1", type: "GT06" } });
    const { onClose, invalidate } = fillAndSend();

    await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    expect(createMock).toHaveBeenCalledWith("t", {
      plate: "PBA-5678",
      type: "TRUCK",
      model: "Hino 500",
      device: { imei: "864512043218876", type: "GT06" },
    });
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["vehicles"] });
  });

  it.each([
    [new ApiError(409, "IMEI_TAKEN"), "This IMEI is already registered. Check the digits on the device label."],
    [new ApiError(409, "PLATE_TAKEN"), "This plate is already registered."],
    [new ApiError(402, "PLAN_LIMIT_REACHED", { maxVehicles: 25 }), "You reached your limit of 25 vehicles. Pay for more in Subscription."],
    [new ApiError(402, "PLAN_LIMIT_REACHED", { maxGpsVehicles: 4 }), "You paid for 4 GPS vehicles. Pay for one more or use a phone."],
    [new ApiError(403, "ACCOUNT_READ_ONLY"), "Your account is read-only until the payment is made."],
    [new Error("network"), "Could not save the vehicle. Try again."],
  ])("shows the API error %#", async (error, message) => {
    createMock.mockRejectedValue(error);
    const { onClose } = fillAndSend();

    expect((await screen.findByRole("alert")).textContent).toBe(message);
    expect(onClose).not.toHaveBeenCalled();
  });

  it("offers installed GPS and phone", () => {
    renderForm();
    expect(screen.getAllByRole("group", { name: "Location from" })).not.toHaveLength(0);
    expect(screen.getByRole("button", { name: "Installed GPS" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Phone" })).toBeTruthy();
  });

  it("saves installed GPS without IMEI", async () => {
    createMock.mockResolvedValue({ plate: "PBA-5678", type: "TRUCK", model: "Hino 500", device: { type: "GT06" } });
    const { onClose } = fillAndSend("");

    await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    expect(createMock.mock.calls[0]?.[1].device).toEqual({ imei: null, type: "GT06" });
  });

  it("shows no id field for a phone, only how to link it", () => {
    renderForm();
    fireEvent.click(screen.getByRole("button", { name: "Phone" }));
    expect(screen.queryByLabelText("IMEI")).toBeNull();
    expect(screen.getByText("The driver turns it on in the Android app.")).toBeTruthy();
  });

  it("edits with PUT, sends the IMEI and keeps the driver and the owner", async () => {
    const vehicle: Vehicle = {
      id: "v1",
      plate: "PBA-5678",
      type: "TRUCK",
      model: "Hino 500",
      driverId: "d1",
      ownerId: "o1",
      speedLimit: 85,
      device: { imei: null, type: "GT06", installationStatus: "PENDING" },
    };
    updateMock.mockResolvedValue(vehicle);
    const { onClose } = renderForm(vehicle);
    expect(screen.getByLabelText<HTMLInputElement>("Plate").value).toBe("PBA-5678");
    expect(screen.getByLabelText<HTMLInputElement>("Speed limit (km/h)").value).toBe("85");
    fireEvent.change(screen.getByLabelText("IMEI"), { target: { value: "864512043218876" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));

    await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    expect(updateMock).toHaveBeenCalledWith("t", "v1", {
      plate: "PBA-5678",
      type: "TRUCK",
      model: "Hino 500",
      driverId: "d1",
      ownerId: "o1",
      speedLimit: 85,
      device: { imei: "864512043218876", type: "GT06" },
    });
    expect(createMock).not.toHaveBeenCalled();
  });

  it("shows the speed limit for a phone", () => {
    renderForm({
      id: "v1",
      plate: "PBA-5678",
      type: "TRUCK",
      model: "Hino 500",
      device: { type: "PHONE", imei: null },
    });

    expect(screen.getByLabelText("Speed limit (km/h)")).toBeTruthy();
  });

  it("leaves the speed limit empty when the API gives no value", async () => {
    const vehicle: Vehicle = {
      id: "v1",
      plate: "PBA-5678",
      type: "TRUCK",
      model: "Hino 500",
      device: { type: "GT06", imei: null },
    };
    updateMock.mockResolvedValue(vehicle);
    renderForm(vehicle);
    expect(screen.getByLabelText<HTMLInputElement>("Speed limit (km/h)").value).toBe("");
    fireEvent.click(screen.getByRole("button", { name: "Save" }));

    await waitFor(() => expect(updateMock).toHaveBeenCalledOnce());
    expect(updateMock.mock.calls[0]?.[2]).not.toHaveProperty("speedLimit");
  });

  it("changes the driver and the owner, but not to a driver with another vehicle", async () => {
    vi.mocked(fetchUsers).mockResolvedValue([
      { id: "d1", name: "Luis", role: "DRIVER", vehicleIds: ["v2"] },
      { id: "d2", name: "Ana", role: "DRIVER", vehicleIds: [] },
      { id: "o1", name: "Marco", role: "VEHICLE_OWNER", vehicleIds: [] },
    ] as never);
    const vehicle: Vehicle = {
      id: "v1",
      plate: "PBA-5678",
      type: "TRUCK",
      model: "Hino 500",
      driverId: null,
      ownerId: "o1",
      device: { imei: null, type: "GT06" },
    };
    updateMock.mockResolvedValue(vehicle);
    renderForm(vehicle, true);

    const driver = await screen.findByLabelText<HTMLSelectElement>("Driver");
    const options = Array.from(driver.options, ({ text, disabled }) => [text, disabled]);
    expect(options).toEqual([["Nobody", false], ["Luis (drives another)", true], ["Ana", false]]);

    fireEvent.change(driver, { target: { value: "d2" } });
    fireEvent.change(screen.getByLabelText("Owner"), { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => expect(updateMock).toHaveBeenCalledOnce());
    expect(updateMock.mock.calls[0]?.[2]).toEqual(expect.objectContaining({ driverId: "d2", ownerId: null }));
  });

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    createMock.mockRejectedValue(new ApiError(409, "PLAN_LIMIT_REACHED", { maxVehicles: 25 }));
    renderForm();
    fireEvent.change(screen.getByLabelText("Placa"), { target: { value: "PBA-5678" } });
    fireEvent.change(screen.getByLabelText("Modelo"), { target: { value: "Hino 500" } });
    expect(screen.getByRole("radio", { name: "Camión" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Agregar vehículo" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Llegaste a tu límite de 25 vehículos. Paga por más en Suscripción.");
  });
});
