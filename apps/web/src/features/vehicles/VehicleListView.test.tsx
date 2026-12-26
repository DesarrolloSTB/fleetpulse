import { afterEach, describe, expect, it, vi } from "vitest";
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { VehicleListView } from "./VehicleListView";
import type { VehicleRow } from "./vehicleRow";

const row: VehicleRow = {
  id: "1",
  plate: "PBA-1234",
  model: "Toyota Hilux",
  type: "PICKUP",
  deviceType: "GT06",
  status: "online",
  speed: "43 km/h",
  lastPosition: "12/2/26, 10:30 AM",
  position: [-2.19, -79.88],
  ignition: null,
  battery: "—",
};

type Props = Parameters<typeof VehicleListView>[0];

function renderView(state: Props["state"], rows: VehicleRow[] = [], variant: Props["variant"] = "table", selection: Pick<Props, "selectedId" | "onSelect"> = {}) {
  const onRetry = vi.fn();
  const onSignIn = vi.fn();
  render(
    <VehicleListView variant={variant} state={state} rows={rows} onRetry={onRetry} onSignIn={onSignIn} {...selection} />,
  );
  return { onRetry, onSignIn };
}

describe("VehicleListView", () => {
  afterEach(cleanup);

  it("shows the loading state", () => {
    renderView("loading");
    expect(screen.getByRole("status").textContent).toBe("Loading vehicles…");
  });

  it("shows the empty state", () => {
    renderView("empty");
    expect(screen.getByRole("status").textContent).toBe("No vehicles yet.");
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("offers the first vehicle to the admin", () => {
    const onAdd = vi.fn();
    render(<VehicleListView variant="table" state="empty" rows={[]} onRetry={vi.fn()} onSignIn={vi.fn()} onAdd={onAdd} />);
    fireEvent.click(screen.getByRole("button", { name: "Add your first vehicle" }));
    expect(onAdd).toHaveBeenCalledOnce();
  });

  it("shows the error state and retries", () => {
    const { onRetry } = renderView("error");
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(onRetry).toHaveBeenCalledOnce();
  });

  it("asks to sign in again when the session expired", () => {
    const { onSignIn } = renderView("unauthorized");
    expect(screen.getByRole("alert").textContent).toContain("Your session expired.");
    fireEvent.click(screen.getByRole("button", { name: "Sign in again" }));
    expect(onSignIn).toHaveBeenCalledOnce();
  });

  it("shows one row per vehicle with all the columns", () => {
    renderView("ready", [row]);
    expect(screen.getAllByRole("columnheader").map((th) => th.textContent)).toEqual([
      "Plate",
      "Model",
      "Device type",
      "Status",
      "Speed",
      "Last position",
    ]);
    const cells = screen.getAllByRole("cell").map((td) => td.textContent);
    expect(cells).toEqual(["PBA-1234", "Toyota Hilux", "GT06", "●Online", "43 km/h", "12/2/26, 10:30 AM"]);
  });

  it.each(["table", "cards"] as const)("says how old the last position is in the %s (FTW-286)", (variant) => {
    renderView("ready", [{ ...row, recordedAt: new Date(Date.now() - 5 * 60_000).toISOString() }], variant);
    expect(screen.getByText("5 min ago")).toBeTruthy();
  });

  it("updates the age of the last position without a new position (FTW-286)", () => {
    vi.useFakeTimers();
    renderView("ready", [{ ...row, recordedAt: new Date().toISOString() }]);
    expect(screen.getByText("now")).toBeTruthy();
    act(() => vi.advanceTimersByTime(2 * 60_000));
    expect(screen.getByText("2 min ago")).toBeTruthy();
    vi.useRealTimers();
  });

  it("shows the pending GPS beside the device type", () => {
    renderView("ready", [{ ...row, pending: "GPS installation pending" }]);
    expect(screen.getAllByRole("cell")[2]?.textContent).toBe("GT06GPS installation pending");
  });

  // FTW-193: the app gives onEdit only to the account admin, so a driver or an owner sees no Edit button.
  it("shows Edit only when the user can edit", () => {
    const onEdit = vi.fn();
    render(<VehicleListView variant="table" state="ready" rows={[row]} onRetry={vi.fn()} onSignIn={vi.fn()} onEdit={onEdit} />);
    fireEvent.click(screen.getByRole("button", { name: "Edit" }));
    expect(onEdit).toHaveBeenCalledWith("1");
    cleanup();

    renderView("ready", [row]);
    expect(screen.queryByRole("button", { name: "Edit" })).toBeNull();
  });

  it("says that there are no archived vehicles", () => {
    render(<VehicleListView variant="table" state="empty" rows={[]} onRetry={vi.fn()} onSignIn={vi.fn()} onRestore={vi.fn()} />);
    expect(screen.getByRole("status").textContent).toBe("No archived vehicles.");
  });

  it("shows Restore and restoreError when viewing archived vehicles", () => {
    const onRestore = vi.fn();
    render(
      <VehicleListView
        variant="table"
        state="ready"
        rows={[row]}
        onRetry={vi.fn()}
        onSignIn={vi.fn()}
        onRestore={onRestore}
        restoreError="Your plan allows 2 vehicles."
      />,
    );
    expect(screen.getByRole("alert").textContent).toBe("Your plan allows 2 vehicles.");
    fireEvent.click(screen.getByRole("button", { name: "Restore" }));
    expect(onRestore).toHaveBeenCalledWith("1");
  });

  it("shows one card per vehicle for the live map panel", () => {
    renderView("ready", [row], "cards");
    expect(screen.queryByRole("table")).toBeNull();
    expect(screen.getByRole("listitem").textContent).toBe("PBA-1234●Online43 km/h · Toyota Hilux12/2/26, 10:30 AM");
  });

  it("makes each card a button that selects its vehicle", () => {
    const onSelect = vi.fn();
    renderView("ready", [row], "cards", { selectedId: null, onSelect });

    const card = screen.getByRole("button", { name: /PBA-1234/ });
    expect(card.getAttribute("aria-pressed")).toBe("false");
    fireEvent.click(card);

    expect(onSelect).toHaveBeenCalledWith("1");
  });

  it("marks the selected card", () => {
    renderView("ready", [row], "cards", { selectedId: "1" });
    expect(screen.getByRole("button", { name: /PBA-1234/ }).getAttribute("aria-pressed")).toBe("true");
  });
});
