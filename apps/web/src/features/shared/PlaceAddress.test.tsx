import { cleanup, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, expect, it, vi } from "vitest";
import { fetchAddress } from "../../services/addressService";
import { LanguageProvider } from "./language";
import { PlaceAddress } from "./PlaceAddress";

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn() }));
afterEach(() => {
  cleanup();
  localStorage.clear();
});

const show = () =>
  render(
    <QueryClientProvider client={new QueryClient()}>
      <LanguageProvider>
        <PlaceAddress accessToken="t" lat={-0.201} lon={-78.492} />
      </LanguageProvider>
    </QueryClientProvider>,
  );

it.each([
  [{ street: "Avenida Amazonas", nearPlace: "Parque El Ejido", city: "Quito" }, "Avenida Amazonas · Near Parque El Ejido"],
  [{ street: "Avenida Amazonas" }, "Avenida Amazonas"],
  [{ nearPlace: "Parque El Ejido" }, "Near Parque El Ejido"],
  [{ city: "Quito" }, "Quito"],
  [{}, "Address not available"],
])("shows %o as %s", async (address, text) => {
  vi.mocked(fetchAddress).mockResolvedValue(address);
  show();
  expect(screen.getByText("Looking for the address…")).toBeTruthy();
  expect(await screen.findByText(text)).toBeTruthy();
});

it("speaks Spanish", async () => {
  localStorage.setItem("fleetpulse-language", "es");
  vi.mocked(fetchAddress).mockResolvedValue({ street: "Avenida Amazonas", nearPlace: "Parque El Ejido" });
  show();
  expect(screen.getByText("Buscando la dirección…")).toBeTruthy();
  expect(await screen.findByText("Avenida Amazonas · Cerca de Parque El Ejido")).toBeTruthy();
});

it("says that there is no address when the request fails", async () => {
  vi.mocked(fetchAddress).mockRejectedValue(new Error("down"));
  show();
  expect(await screen.findByText("Address not available")).toBeTruthy();
});
