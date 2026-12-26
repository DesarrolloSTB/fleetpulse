import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { Button } from "./Button";

describe("Button", () => {
  afterEach(cleanup);

  it("renders children and forwards click events", () => {
    const onClick = vi.fn();
    render(<Button onClick={onClick}>Save</Button>);

    const button = screen.getByRole("button", { name: "Save" });
    fireEvent.click(button);

    expect(onClick).toHaveBeenCalledTimes(1);
  });

  it("is primary by default", () => {
    render(<Button>Save</Button>);

    expect(screen.getByRole("button")).toHaveProperty("className", "fp-button fp-button--primary");
  });

  it("uses the danger variant for an action that deletes", () => {
    render(<Button variant="danger">Delete</Button>);

    expect(screen.getByRole("button").className).toContain("fp-button--danger");
  });

  it("uses the secondary variant and keeps the caller class", () => {
    render(
      <Button variant="secondary" className="wide">
        Cancel
      </Button>,
    );

    expect(screen.getByRole("button")).toHaveProperty("className", "fp-button fp-button--secondary wide");
  });
});
