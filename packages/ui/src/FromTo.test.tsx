import { render } from "@testing-library/react";
import { expect, it } from "vitest";
import { FromTo } from "./FromTo";

it("draws the mark between two places, and says a word to a screen reader", () => {
  const { container } = render(<FromTo from="Tulcán" to="Quito" word="to" />);
  expect(container.textContent).toBe("Tulcán to Quito");
  expect(container.querySelector(".fp-way-mark")!.getAttribute("aria-hidden")).toBe("true");
});
