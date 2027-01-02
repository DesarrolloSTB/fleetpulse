import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "../../services/apiClient";
import { archiveVehicle } from "../../services/vehicleService";
import { LanguageProvider } from "../shared/language";
import { ArchiveVehicle } from "./ArchiveVehicle";

vi.mock("../../services/vehicleService", () => ({ archiveVehicle: vi.fn() }));

function renderArchive() {
  const onClose = vi.fn();
  const client = new QueryClient();
  const invalidate = vi.spyOn(client, "invalidateQueries");
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <ArchiveVehicle accessToken="t" id="v1" plate="PBA-5678" onClose={onClose} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
  return { onClose, invalidate };
}

describe("ArchiveVehicle", () => {
  afterEach(() => cleanup());

  it("asks before archiving", async () => {
    vi.mocked(archiveVehicle).mockResolvedValue(undefined);
    const { onClose, invalidate } = renderArchive();
    const question = screen.getByRole("dialog", { name: "Archive vehicle" });
    expect(question.textContent).toContain("PBA-5678");

    fireEvent.click(within(question).getByRole("button", { name: "Archive" }));
    await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    expect(archiveVehicle).toHaveBeenCalledWith("t", "v1");
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["vehicles"] });
  });

  it.each([
    [new ApiError(409, "VEHICLE_HAS_TRIPS"), "This vehicle has active or planned trips. End them before archiving."],
    [new ApiError(409, "VEHICLE_HAS_SOS"), "Attend the SOS of this vehicle first."],
  ])("shows the archive error", async (error, message) => {
    vi.mocked(archiveVehicle).mockRejectedValue(error);
    renderArchive();
    fireEvent.click(screen.getByRole("button", { name: "Archive" }));
    expect((await screen.findByRole("alert")).textContent).toBe(message);
  });
});
