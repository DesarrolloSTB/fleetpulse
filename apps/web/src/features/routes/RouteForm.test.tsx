import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { fetchAddress } from "../../services/addressService";
import { ApiError } from "../../services/apiClient";
import { searchPlaces } from "../../services/placeService";
import { calculateRoute, createRoute, updateRoute } from "../../services/routeService";
import { LanguageProvider } from "../shared/language";
import { savedRoute } from "../trips/tripFixtures";
import { RouteForm } from "./RouteForm";

vi.mock("../../services/addressService");
vi.mock("../../services/placeService");
vi.mock("../../services/routeService");
vi.mock("../vehicles/useVehicleList", () => ({ useVehicleList: () => ({ rows: [{ position: null }, { position: [0.81, -77.71] }] }) }));

type Spot = { lat: number; lng: number };
const leaflet = vi.hoisted(() => ({
  flyToBounds: vi.fn(),
  click: undefined as undefined | ((event: { latlng: { lat: number; lng: number } }) => void),
  drop: {} as Record<string, (event: { target: { getLatLng: () => { lat: number; lng: number } } }) => void>,
}));
vi.mock("../map/BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));
// jsdom cannot draw Leaflet: keep what the map says to its layers.
vi.mock("react-leaflet", () => ({
  Marker: ({ title, eventHandlers }: { title: string; eventHandlers: { dragend: (typeof leaflet.drop)[string] } }) => {
    leaflet.drop[title] = eventHandlers.dragend;
    return <i title={title} />;
  },
  Polyline: () => null,
  useMap: () => ({ flyToBounds: leaflet.flyToBounds, getSize: () => ({ x: 1200, y: 800 }), getContainer: () => document.body, on: vi.fn(), off: vi.fn() }),
  useMapEvents: (handlers: { click: typeof leaflet.click }) => {
    leaflet.click = handlers.click;
    return null;
  },
}));

const TULCAN = { lat: 0.812, lng: -77.717 };
const QUITO = { lat: -0.22, lng: -78.51 };
const onClose = vi.fn();
const tap = (latlng: Spot) => act(() => leaflet.click!({ latlng }));
const field = (name: string) => screen.getByLabelText<HTMLInputElement>(name);
const hint = () => screen.getByRole("status").textContent;
const save = () => screen.getByRole<HTMLButtonElement>("button", { name: "Save route" });

function open(route?: typeof savedRoute) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <LanguageProvider>
        <RouteForm accessToken="t" route={route} onClose={onClose} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  Element.prototype.scrollIntoView = vi.fn();
  vi.mocked(fetchAddress).mockImplementation(async (_, lat) =>
    lat > 0 ? { street: "Olmedo", nearPlace: "Parque Central", city: "Tulcán" } : { street: "Avenida Amazonas", city: "Quito" });
  vi.mocked(calculateRoute).mockResolvedValue({ geometry: savedRoute.geometry!, distanceKm: 237.2, durationMin: 228, calculationType: "TRUCK" });
  vi.mocked(searchPlaces).mockResolvedValue([{ name: "Quito", province: "Pichincha", lat: -0.22, lon: -78.51 }]);
  vi.mocked(createRoute).mockResolvedValue(savedRoute);
});
afterEach(() => {
  cleanup();
  localStorage.clear();
  vi.clearAllMocks();
});

it("makes a route with two taps and one button, without writing", async () => {
  open();
  expect(leaflet.flyToBounds).toHaveBeenCalledWith([[0.81, -77.71]], expect.anything());
  expect(hint()).toBe("Tap the start on the map");
  tap(TULCAN);
  await waitFor(() => expect(field("Start").value).toBe("Olmedo, Tulcán"));
  expect(screen.getByText("Near Parque Central")).toBeTruthy();
  expect(hint()).toBe("Now tap the destination");
  tap(QUITO);
  await waitFor(() => expect(hint()).toBe("237 km · 3 h 48 min · For trucks"));
  await waitFor(() => expect(field("Name of the route").value).toBe("Tulcán → Quito"));
  tap(TULCAN);
  expect(field("Destination").value).toBe("Avenida Amazonas, Quito");

  fireEvent.click(save());
  await waitFor(() => expect(onClose).toHaveBeenCalled());
  expect(createRoute).toHaveBeenCalledWith("t", {
    name: "Tulcán → Quito",
    origin: { name: "Olmedo, Tulcán", lat: 0.812, lon: -77.717 },
    destination: { name: "Avenida Amazonas, Quito", lat: -0.22, lon: -78.51 },
    calculationType: "TRUCK",
    listed: true,
  });
});

it("finds a written place, and the map goes there", async () => {
  open();
  fireEvent.focus(field("Destination"));
  expect(hint()).toBe("Now tap the destination");
  fireEvent.change(field("Destination"), { target: { value: "qu" } });
  fireEvent.change(field("Destination"), { target: { value: "quit" } });
  fireEvent.click(await screen.findByRole("button", { name: /Pichincha/ }));
  expect(searchPlaces).toHaveBeenCalledExactlyOnceWith("t", "quit");
  expect(field("Destination").value).toBe("Quito");
  expect(fetchAddress).not.toHaveBeenCalled();
  expect(leaflet.flyToBounds).toHaveBeenLastCalledWith([[-0.22, -78.51]], expect.anything());
  expect(hint()).toBe("Tap the start on the map");
});

it("chooses the first place with Enter, and closes the list with Escape", async () => {
  open();
  fireEvent.change(field("Start"), { target: { value: "quito" } });
  await screen.findByRole("button", { name: /Pichincha/ });
  expect(fireEvent.keyDown(field("Start"), { key: "Escape" })).toBe(false);
  expect(fireEvent.keyDown(field("Start"), { key: "Escape" })).toBe(true);
  expect(screen.queryByRole("button", { name: /Pichincha/ })).toBeNull();
  expect(field("Start").value).toBe("");

  fireEvent.change(field("Start"), { target: { value: "quito" } });
  await screen.findByRole("button", { name: /Pichincha/ });
  expect(fireEvent.keyDown(field("Start"), { key: "Enter" })).toBe(false);
  expect(field("Start").value).toBe("Quito");
});

it.each([
  ["nothing", () => vi.mocked(searchPlaces).mockResolvedValue([]), "No place with that name. Tap the map."],
  ["an error", () => vi.mocked(searchPlaces).mockRejectedValue(new ApiError(500)), "Could not search. Tap the map."],
])("says what to do when the search gives %s", async (_, prepare, text) => {
  prepare();
  open();
  fireEvent.change(field("Start"), { target: { value: "xyz" } });
  expect(await screen.findByText(text)).toBeTruthy();
});

it("lets the person write the name when a place has no address", async () => {
  vi.mocked(fetchAddress).mockResolvedValue({});
  vi.mocked(searchPlaces).mockResolvedValue([]);
  open();
  tap(TULCAN);
  tap(QUITO);
  expect(await screen.findAllByText("Without an address. Write a name.")).toHaveLength(2);
  expect(save().disabled).toBe(true);
  fireEvent.change(field("Start"), { target: { value: "Our yard" } });
  fireEvent.click(await screen.findByRole("button", { name: "Call this place “Our yard”" }));
  fireEvent.change(field("Destination"), { target: { value: "Port" } });
  fireEvent.blur(field("Destination"));
  expect(field("Name of the route").value).toBe("Our yard → Port");
  expect(save().disabled).toBe(false);
});

it("empties the field to write another place, and gives the first one back when nothing is chosen", async () => {
  open(savedRoute);
  fireEvent.focus(field("Start"));
  expect(field("Start").value).toBe("");
  expect(field("Start").placeholder).toBe("Quito");
  fireEvent.change(field("Start"), { target: { value: "amb" } });
  fireEvent.blur(field("Start"));
  expect(field("Start").value).toBe("Quito");
});

it("keeps the chosen place when the mark had no address", async () => {
  vi.mocked(fetchAddress).mockResolvedValue({});
  vi.mocked(searchPlaces).mockResolvedValue([{ name: "Cuenca", province: "Azuay", lat: -2.9, lon: -79 }]);
  open();
  tap(TULCAN);
  await screen.findByText("Without an address. Write a name.");
  act(() => field("Start").focus());
  fireEvent.change(field("Start"), { target: { value: "cue" } });
  fireEvent.click(await screen.findByRole("button", { name: /Cuenca/ }));
  expect(field("Start").value).toBe("Cuenca");
});

it("does not take a place of the search before with Enter", async () => {
  vi.mocked(searchPlaces).mockResolvedValue([{ name: "Cuenca", province: "Azuay", lat: -2.9, lon: -79 }]);
  open();
  fireEvent.change(field("Start"), { target: { value: "cuenca" } });
  await screen.findByRole("button", { name: /Cuenca/ });
  fireEvent.change(field("Start"), { target: { value: "quito" } });
  fireEvent.keyDown(field("Start"), { key: "Enter" });
  expect(field("Start").value).toBe("quito");
});

it("moves a mark, and removes one to set it again", async () => {
  open();
  tap(TULCAN);
  tap(QUITO);
  await waitFor(() => expect(calculateRoute).toHaveBeenCalledOnce());
  act(() => leaflet.drop.Destination!({ target: { getLatLng: () => ({ lat: -0.3, lng: -78.5 }) } }));
  await waitFor(() => expect(calculateRoute).toHaveBeenLastCalledWith("t", expect.objectContaining({ destination: { lat: -0.3, lon: -78.5 } })));
  fireEvent.click(screen.getByRole("button", { name: "Remove: Start" }));
  expect(screen.queryByTitle("Start")).toBeNull();
  expect(hint()).toBe("Tap the start on the map");
});

it.each([
  [422, "There is no route between these places."],
  [500, "Could not calculate the route. Move a mark to try again."],
])("says why there is no path after a %s", async (status, text) => {
  vi.mocked(calculateRoute).mockRejectedValue(new ApiError(status));
  open();
  tap(TULCAN);
  tap(QUITO);
  await waitFor(() => expect(hint()).toBe(text));
});

it("warns when the path is not for trucks", async () => {
  vi.mocked(calculateRoute).mockResolvedValue({ geometry: savedRoute.geometry!, distanceKm: 12, durationMin: 25, calculationType: "STRAIGHT_LINE" });
  open();
  tap(TULCAN);
  tap(QUITO);
  expect(await screen.findByText(/only a straight line/)).toBeTruthy();
});

it("changes the path and the name of a saved route without asking for its addresses", async () => {
  vi.mocked(updateRoute).mockResolvedValue(savedRoute);
  open(savedRoute);
  expect(field("Name of the route").value).toBe("First");
  fireEvent.change(screen.getByLabelText("Path"), { target: { value: "CAR" } });
  fireEvent.change(field("Name of the route"), { target: { value: "By the coast" } });
  fireEvent.click(save());
  await waitFor(() => expect(updateRoute).toHaveBeenCalledWith("t", "r1", expect.objectContaining({ name: "By the coast", calculationType: "CAR", origin: savedRoute.origin })));
  expect(fetchAddress).not.toHaveBeenCalled();
});

it("asks before it loses a place of the map", async () => {
  open();
  tap(TULCAN);
  act(() => screen.getByRole<HTMLDialogElement>("dialog").close());
  expect(await screen.findByRole("dialog", { name: "Discard changes?" })).toBeTruthy();
});

it("speaks Spanish", async () => {
  localStorage.setItem("fleetpulse-language", "es");
  vi.mocked(calculateRoute).mockResolvedValue({ geometry: savedRoute.geometry!, distanceKm: 88, durationMin: 125, calculationType: "CAR" });
  open();
  expect(hint()).toBe("Toca la salida en el mapa");
  tap(TULCAN);
  await waitFor(() => expect(field("Salida").value).toBe("Olmedo, Tulcán"));
  expect(screen.getByText("Cerca de Parque Central")).toBeTruthy();
  tap(QUITO);
  await waitFor(() => expect(hint()).toBe("88 km · 2 h 5 min · Para autos"));
  expect(screen.getByText(/El servicio de camiones no respondió/)).toBeTruthy();
});
