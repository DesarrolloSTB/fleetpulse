import { render, screen } from "@testing-library/react";
import { expect, it } from "vitest";
import { Loader } from "./Loader";

it("says what loads and shows only the three lanes of the F", () => {
  const { container } = render(<Loader label="Loading trips…" />);
  expect(screen.getByRole("status").textContent).toBe("Loading trips…");
  expect(container.querySelectorAll("path")).toHaveLength(3);
  expect(container.firstElementChild!.getAttribute("aria-busy")).toBe("true");
});
