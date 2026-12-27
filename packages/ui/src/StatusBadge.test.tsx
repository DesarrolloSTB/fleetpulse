import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { StatusBadge } from "./StatusBadge";

describe("StatusBadge", () => {
  afterEach(cleanup);

  it.each([
    ["online", "●", "Online"],
    ["stopped", "Ⅱ", "Tracking stopped"],
    ["parked", "■", "Parked"],
    ["offline", "○", "No signal"],
    ["no-data", "–", "No data"],
    ["alert", "!", "Alert"],
  ] as const)("shows color class, icon and text for %s", (status, icon, text) => {
    const { container } = render(<StatusBadge status={status} />);
    const badge = container.firstElementChild!;

    expect(badge.className).toBe(`fp-badge fp-badge--${status}`);
    expect(badge.textContent).toBe(`${icon}${text}`);
  });

  it("uses the custom label and hides the icon from screen readers", () => {
    render(<StatusBadge status="online" label="Moving" />);

    expect(screen.getByText("Moving")).toBeDefined();
    expect(screen.getByText("●").getAttribute("aria-hidden")).toBe("true");
  });

  it("speaks Spanish", () => {
    render(<StatusBadge status="stopped" language="es" />);

    expect(screen.getByText("Rastreo detenido")).toBeDefined();
  });
});
