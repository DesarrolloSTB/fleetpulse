import { expect, it, vi } from "vitest";
import { apiGet } from "./apiClient";
import { searchPlaces } from "./placeService";

vi.mock("./apiClient");

it("sends the text of the person in a safe way", async () => {
  await searchPlaces("t", "San José & Co");
  expect(apiGet).toHaveBeenCalledWith("/v1/places?q=San%20Jos%C3%A9%20%26%20Co", "t");
});
