import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import type { Vehicle } from "../../model/vehicle";
import { archiveVehicle, createVehicle, updateVehicle } from "../../services/vehicleService";
import { AddVehicleForm } from "./AddVehicleForm";
import { LanguageProvider } from "../shared/language";

vi.mock("../../services/vehicleService", () => ({
  archiveVehicle: vi.fn(),
  createVehicle: vi.fn(),
  updateVehicle: vi.fn(),
}));
const archiveMock = vi.mocked(archiveVehicle);
const createMock = vi.mocked(createVehicle);
const updateMock = vi.mocked(updateVehicle);

function renderForm(vehicle?: Vehicle) {
  const onClose = vi.fn();
  const client = new QueryClient();
  const invalidate = vi.spyOn(client, "invalidateQueries");
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <AddVehicleForm accessToken="t" vehicle={vehicle} onClose={onClose} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
  return { onClose, invalidate };
}

function fillAndSend(imei = "864512043218876") {
  const result = renderForm();
  fireEvent.change(screen.getByLabelText("Plate"), { target: { value: " PBA-5678 " } });
  fireEvent.change(screen.getByLabelText("Type"), { target: { value: "TRUCK" } });
  fireEvent.change(screen.getByLabelText("Model"), { target: { value: "Hino 500" } });
  fireEvent.change(screen.getByLabelText("IMEI of the GPS device (optional)"), { target: { value: imei } });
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

  // FTW-193: the phone can be the GPS in every plan, so the form is the same for all plans.
  it("offers the WanWay GS10G and the phone as GPS, with no GPS origin", () => {
    renderForm();
    const select = screen.getByLabelText("GPS device");
    expect(Array.from(select.querySelectorAll("option"), (option) => option.textContent)).toEqual(["WanWay GS10G", "Phone"]);
    expect(screen.queryByLabelText("GPS origin")).toBeNull();
  });

  it("saves a WanWay GS10G without IMEI", async () => {
    createMock.mockResolvedValue({ plate: "PBA-5678", type: "TRUCK", model: "Hino 500", device: { type: "GT06" } });
    const { onClose } = fillAndSend("");

    await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    expect(createMock.mock.calls[0]?.[1].device).toEqual({ imei: null, type: "GT06" });
  });

  it("shows no id field for a phone, only how to link it", () => {
    renderForm();
    fireEvent.change(screen.getByLabelText("GPS device"), { target: { value: "PHONE" } });
    expect(screen.queryByLabelText("IMEI of the GPS device (optional)")).toBeNull();
    expect(screen.getByText("Log in to the Android app on that phone and turn on Phone GPS.")).toBeTruthy();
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
    fireEvent.change(screen.getByLabelText("IMEI of the GPS device (optional)"), { target: { value: "864512043218876" } });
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

  it("asks to attend the SOS before the archive (FTW-268)", async () => {
    archiveMock.mockRejectedValueOnce(new ApiError(409, "VEHICLE_HAS_SOS"));
    renderForm({ id: "v-1", plate: "PBA-5678", type: "TRUCK", model: "Hino 500", device: { imei: null, type: "GT06" } });
    fireEvent.click(screen.getByRole("button", { name: "Archive vehicle" }));
    fireEvent.click(screen.getByRole("button", { name: "Archive" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Attend the SOS of this vehicle first.");
  });

  it("confirms and archives an existing vehicle and shows trip conflict errors", async () => {
    const existing: Vehicle = {
      id: "v-1",
      plate: "PBA-5678",
      type: "TRUCK",
      model: "Hino 500",
      device: { imei: "864512043218876", type: "GT06" },
    };
    archiveMock.mockRejectedValueOnce(new ApiError(409, "VEHICLE_HAS_TRIPS"));
    const { onClose, invalidate } = renderForm(existing);

    fireEvent.change(screen.getByLabelText("Model"), { target: { value: "Hino 700" } });
    fireEvent.click(screen.getByRole("button", { name: "Archive vehicle" }));
    expect(screen.getByRole("dialog", { name: "Archive vehicle" }).textContent).toContain("Subscription");
    fireEvent.click(screen.getByRole("button", { name: "Archive" }));

    expect((await screen.findByRole("alert")).textContent).toBe(
      "This vehicle has active or planned trips. End them before archiving.",
    );
    expect(onClose).not.toHaveBeenCalled();

    fireEvent.click(within(screen.getByRole("dialog", { name: "Archive vehicle" })).getByRole("button", { name: "Cancel" }));
    expect(screen.getByLabelText<HTMLInputElement>("Model").value).toBe("Hino 700");

    fireEvent.click(screen.getByRole("button", { name: "Archive vehicle" }));
    archiveMock.mockResolvedValueOnce(undefined);
    fireEvent.click(screen.getByRole("button", { name: "Archive" }));
    await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    expect(archiveMock).toHaveBeenCalledWith("t", "v-1");
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["vehicles"] });
  });

  it("speaks Spanish (FTW-315)", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    createMock.mockRejectedValue(new ApiError(409, "PLAN_LIMIT_REACHED", { maxVehicles: 25 }));
    renderForm();
    fireEvent.change(screen.getByLabelText("Placa"), { target: { value: "PBA-5678" } });
    fireEvent.change(screen.getByLabelText("Modelo"), { target: { value: "Hino 500" } });
    expect(screen.getByRole("option", { name: "Camión" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Agregar vehículo" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Llegaste a tu límite de 25 vehículos. Paga por más en Suscripción.");
  });
});
