import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Me } from "../model/user";
import { AppShell } from "./AppShell";
import { menuFor } from "./menu";
import { TabBar } from "./TabBar";

const admin: Me = { userId: "u1", accountId: "a1", name: "Ana", role: "ACCOUNT_ADMIN", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true };
const labels = (parent: HTMLElement) => within(parent).getAllByRole("button", { hidden: true }).map((button) => button.textContent);
const bar = () => screen.getByRole("navigation", { name: "Main" });

/** Moves the finger over a bar 500 px wide. */
function drag(from: number, to: number) {
  const nav = bar();
  nav.getBoundingClientRect = () => ({ left: 0, width: 500 }) as DOMRect;
  nav.setPointerCapture = vi.fn();
  fireEvent(nav, new MouseEvent("pointerdown", { bubbles: true, clientX: from }));
  fireEvent(nav, new MouseEvent("pointermove", { bubbles: true, clientX: to }));
  fireEvent(nav, new MouseEvent("pointerup", { bubbles: true, clientX: to }));
}

describe("TabBar", () => {
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it("gives the admin four daily sections, and the other six and Logout in More", () => {
    vi.stubGlobal("matchMedia", () => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
    const onSignOut = vi.fn();
    render(
      <AppShell menu={menuFor(admin)} page="users" onNavigate={vi.fn()} userName="Ana Torres" userDetail="Account admin" onSignOut={onSignOut}>
        content
      </AppShell>,
    );
    expect(labels(bar())).toEqual(["Live map", "Trips", "Vehicles", "Alerts", "More"]);
    const more = screen.getByRole("group", { name: "More sections", hidden: true });
    expect(labels(more)).toEqual(["Saved routes", "Customers", "Users", "Route history", "Subscription", "Account", "Logout"]);
    // Users is inside More, so the glass is on More.
    expect(within(bar()).getByText("More").getAttribute("aria-current")).toBe("true");
    fireEvent.click(within(more).getByText("Logout"));
    expect(onSignOut).toHaveBeenCalledOnce();
  });

  it("shows the side menu on a computer, with the glass on the current page", () => {
    vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
    const onNavigate = vi.fn();
    render(
      <AppShell menu={menuFor(admin)} page="trips" onNavigate={onNavigate} userName="Ana Torres" userDetail="Account admin" onSignOut={vi.fn()}>
        content
      </AppShell>,
    );
    const track = bar().querySelector<HTMLElement>(".fp-drag")!;
    expect(track.style.getPropertyValue("--at")).toBe("1");
    expect(screen.getByRole("button", { name: "Trips" }).getAttribute("aria-current")).toBe("page");
    track.getBoundingClientRect = () => ({ top: 0, height: 1000 }) as DOMRect;
    track.setPointerCapture = vi.fn();
    fireEvent(track, new MouseEvent("pointerdown", { bubbles: true, clientY: 150 }));
    fireEvent(track, new MouseEvent("pointermove", { bubbles: true, clientY: 250 }));
    fireEvent(track, new MouseEvent("pointerup", { bubbles: true, clientY: 250 }));
    expect(onNavigate).toHaveBeenCalledExactlyOnceWith("vehicles");
  });

  it("opens the section that is tapped, on the bar and in More", () => {
    const onNavigate = vi.fn();
    render(<TabBar menu={menuFor(admin)} page="map" onNavigate={onNavigate} account="Ana" />);
    fireEvent.click(screen.getByText("Trips"));
    fireEvent.click(screen.getByText("Customers"));
    expect(onNavigate.mock.calls).toEqual([["trips"], ["customers"]]);
  });

  it("opens the section where the finger lets the glass go", () => {
    const onNavigate = vi.fn();
    render(<TabBar menu={menuFor(admin)} page="map" onNavigate={onNavigate} account="Ana" />);
    drag(50, 350);
    expect(onNavigate).toHaveBeenCalledExactlyOnceWith("alerts");
    const showPopover = vi.fn();
    document.getElementById("more-sections")!.showPopover = showPopover;
    drag(50, 480);
    expect(showPopover).toHaveBeenCalledOnce();
    expect(onNavigate).toHaveBeenCalledOnce();
  });

  it("shows the drop of glass only while the finger is on the bar", () => {
    render(<TabBar menu={menuFor(admin)} page="map" onNavigate={vi.fn()} account="Ana" />);
    expect(bar().className).toBe("fp-tabbar fp-drag");
    fireEvent(bar(), new MouseEvent("pointerdown", { bubbles: true, clientX: 0 }));
    expect(bar().className).toBe("fp-tabbar fp-drag fp-drag--press");
    fireEvent(bar(), new MouseEvent("pointercancel", { bubbles: true }));
    expect(bar().className).toBe("fp-tabbar fp-drag");
  });

  it("takes a very short movement as a tap", () => {
    const onNavigate = vi.fn();
    render(<TabBar menu={menuFor(admin)} page="map" onNavigate={onNavigate} account="Ana" />);
    drag(50, 53);
    expect(onNavigate).not.toHaveBeenCalled();
  });

  it("gives the vehicle owner the daily sections, and the history in More", () => {
    render(<TabBar menu={menuFor({ ...admin, role: "VEHICLE_OWNER" })} page="history" onNavigate={vi.fn()} account="Ana" />);
    expect(labels(bar())).toEqual(["Live map", "Trips", "My vehicles", "Alerts", "More"]);
    expect(screen.getByText("Route history").getAttribute("aria-current")).toBe("page");
  });

  it("shows the whole menu of the driver, without More", () => {
    render(<TabBar menu={menuFor({ ...admin, role: "DRIVER" })} page="map" onNavigate={vi.fn()} />);
    expect(labels(bar())).toEqual(["My vehicle", "Alerts", "Account"]);
    expect(screen.queryByText("More")).toBeNull();
  });
});
