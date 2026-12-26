import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import type { DivIcon } from "leaflet";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import { AlertsMap, type AlertsMapProps } from "./AlertsMap";

const map = vi.hoisted(() => ({
  flyToBounds: vi.fn(),
  getSize: vi.fn(() => ({ x: 1100, y: 600 })),
  getZoom: () => 12,
  // Under the red band of an SOS.
  getContainer: () => ({ getBoundingClientRect: () => ({ left: 0, top: 180, right: 390, bottom: 780 }) }),
}));

vi.mock("../map/BaseMap", () => ({ BaseMap: ({ children }: { children?: ReactNode }) => <div>{children}</div> }));
// jsdom cannot draw Leaflet layers: a marker is a button with its icon here.
vi.mock("react-leaflet", () => ({
  Marker: ({ title, icon, eventHandlers }: { title: string; icon: DivIcon; eventHandlers: { click: () => void } }) => (
    <button aria-label={title} data-icon={String(icon.options.html)} onClick={eventHandlers.click} />
  ),
  useMap: () => map,
}));

const speed: Alert = { id: "a", vehicleId: "v1", type: "OVER_SPEED", startedAt: "2026-12-26T10:00:00Z", lat: -0.2, lon: -78.5 };
const sos: Alert = { ...speed, id: "b", type: "SOS", lat: -0.3 };
const noPlace: Alert = { ...speed, id: "c", type: "LOW_BATTERY", lat: undefined, lon: undefined };
const onSelect = vi.fn();
const view = (props: Partial<AlertsMapProps> = {}) => <AlertsMap alerts={[speed, sos, noPlace]} filterKey="open" small={false} onSelect={onSelect} {...props} />;
const lastMove = () => map.flyToBounds.mock.lastCall!;

describe("AlertsMap", () => {
  beforeEach(() => vi.stubGlobal("matchMedia", () => ({ matches: false })));
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    vi.unstubAllGlobals();
  });

  it("draws only the alerts with a place, with the color of their importance", () => {
    render(view());
    expect(screen.getAllByRole("button").map((marker) => marker.getAttribute("aria-label"))).toEqual(["Speed limit exceeded", "Emergency SOS"]);
    expect(screen.getByLabelText("Emergency SOS").dataset.icon).toContain("fp-pin--critical");
    fireEvent.click(screen.getByLabelText("Speed limit exceeded"));
    expect(onSelect).toHaveBeenCalledExactlyOnceWith(speed);
  });

  it("shows every alert of new filters, but does not move with a new alert", () => {
    const { rerender } = render(view({ alerts: [speed] }));
    expect(lastMove()).toEqual([[[-0.2, -78.5]], expect.objectContaining({ animate: false })]);
    rerender(view());
    expect(map.flyToBounds).toHaveBeenCalledOnce();
    rerender(view({ filterKey: "all" }));
    expect(lastMove()).toEqual([[[-0.2, -78.5], [-0.3, -78.5]], expect.objectContaining({ animate: true })]);
  });

  it("flies to the chosen alert, beside the detail, and stays there when it closes", () => {
    const { rerender } = render(view());
    rerender(view({ selectedId: "b" }));
    expect(lastMove()).toEqual([[[-0.3, -78.5]], expect.objectContaining({ paddingBottomRight: [380, 40] })]);
    rerender(view());
    expect(map.flyToBounds).toHaveBeenCalledTimes(2);
  });

  it("uses the place of the list on a small computer, where the detail hides it", () => {
    map.getSize.mockReturnValue({ x: 784, y: 600 });
    render(view({ selectedId: "b" }));
    expect(lastMove()[1]).toMatchObject({ paddingTopLeft: [40, 40], paddingBottomRight: [380, 40] });
    map.getSize.mockReturnValue({ x: 1100, y: 600 });
  });

  it("leaves the chosen alert between the top bar and the detail of a phone, under an SOS", () => {
    document.body.insertAdjacentHTML("beforeend", '<header class="fp-topbar"></header>');
    const bar = document.querySelector(".fp-topbar")!;
    bar.getBoundingClientRect = () => ({ bottom: 250 }) as DOMRect;
    render(view({ small: true, selectedId: "b" }));
    expect(lastMove()[1]).toMatchObject({ paddingTopLeft: [40, 110], paddingBottomRight: [40, 440] });
    bar.remove();
  });

  it("does not move for a chosen alert without a place, or with motion for a person who does not want it", () => {
    const { rerender } = render(view());
    rerender(view({ selectedId: "c" }));
    expect(map.flyToBounds).toHaveBeenCalledOnce();
    vi.stubGlobal("matchMedia", () => ({ matches: true }));
    rerender(view({ selectedId: "a" }));
    expect(lastMove()[1]).toMatchObject({ animate: false });
  });
});
