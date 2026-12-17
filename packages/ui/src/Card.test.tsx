import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { Card } from "./Card";

describe("Card", () => {
  afterEach(cleanup);

  it("shows the title as a heading and the content", () => {
    render(<Card title="Vehicles">12 online</Card>);

    expect(screen.getByRole("heading", { name: "Vehicles" })).toBeDefined();
    expect(screen.getByText("12 online")).toBeDefined();
  });

  it("has no heading when there is no title", () => {
    render(<Card>12 online</Card>);

    expect(screen.queryByRole("heading")).toBeNull();
  });
});
