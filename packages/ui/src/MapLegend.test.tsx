import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { MapLegend } from "./MapLegend";
import { MAP_STATES } from "./VehicleMapState";

describe("MapLegend", () => {
  afterEach(cleanup);

  it("renders a labelled wrapper with heading and lists all map states with icon and text", () => {
    const { container } = render(<MapLegend />);

    const heading = screen.getByRole("heading", { level: 2, name: "Map legend" });
    const wrapper = container.firstElementChild!;
    expect(wrapper.tagName).toBe("DIV");
    expect(wrapper.getAttribute("aria-labelledby")).toBe(heading.id);

    const list = screen.getByRole("list");
    expect(list.getAttribute("role")).toBe("list");

    const items = screen.getAllByRole("listitem");
    expect(items).toHaveLength(MAP_STATES.length);

    for (const { icon, text } of MAP_STATES) {
      expect(screen.getByText(text)).toBeDefined();
      expect(screen.getByText(icon).getAttribute("aria-hidden")).toBe("true");
    }
  });

  it("supports a custom title and heading level", () => {
    render(<MapLegend title="Vehicle states" headingLevel="h3" />);

    expect(screen.getByRole("heading", { level: 3, name: "Vehicle states" })).toBeDefined();
  });
});
