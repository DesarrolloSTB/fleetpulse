import { render } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { TopBar } from "./TopBar";

it("tells the page where the bar ends, so the live map goes under it (FTW-243)", () => {
  document.head.insertAdjacentHTML("beforeend", "<style>.fp-topbar { top: 12px }</style>");
  vi.spyOn(HTMLElement.prototype, "offsetHeight", "get").mockReturnValue(64);

  const { container } = render(<TopBar title="Live map" />);

  expect(container.style.getPropertyValue("--bar")).toBe("76px");
});
