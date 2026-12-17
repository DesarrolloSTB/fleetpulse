import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { AccountPage } from "./AccountPage";

vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({ state: "ready", rows: [{ plate: "PCQ-4821" }], retry: vi.fn() }),
}));

describe("AccountPage", () => {
  afterEach(cleanup);

  it("shows the driver and logs out", () => {
    const onSignOut = vi.fn();
    render(<AccountPage accessToken="t" name="Driver Dos" onSignOut={onSignOut} />);
    expect(screen.getByText("Driver Dos")).toBeTruthy();
    expect(screen.getByText("Driver · PCQ-4821")).toBeTruthy();
    // Change password and Notifications come with later tasks.
    expect((screen.getByRole("button", { name: /Change password/ }) as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(onSignOut).toHaveBeenCalledOnce();
  });
});
