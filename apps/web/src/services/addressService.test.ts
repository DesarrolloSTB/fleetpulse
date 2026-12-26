import { expect, it, vi } from "vitest";
import { fetchAddress } from "./addressService";
import { apiGet } from "./apiClient";

vi.mock("./apiClient", () => ({ apiGet: vi.fn() }));

it("asks for the address of a position", async () => {
  await fetchAddress("t", -0.201, -78.492);
  expect(apiGet).toHaveBeenCalledWith("/v1/addresses?lat=-0.201&lon=-78.492", "t");
});
