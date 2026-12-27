import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { renderHook, waitFor } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { fetchPhoneLink } from "../../services/vehicleService";
import { useLinkedPhone } from "./useLinkedPhone";

vi.mock("../../services/vehicleService");
vi.mock("../../auth/useSession", () => ({ useSession: () => ({ accessToken: "t" }) }));

const client = new QueryClient();
const linkedPhone = (enabled = true) =>
  renderHook(() => useLinkedPhone("v1", enabled), {
    wrapper: ({ children }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>,
  }).result;

it("asks only when the person is going to link, and never shows an old answer", async () => {
  linkedPhone(false);
  expect(fetchPhoneLink).not.toHaveBeenCalled();

  vi.mocked(fetchPhoneLink).mockResolvedValueOnce({ linkedBy: "Carlos M." });
  const first = linkedPhone();
  expect(first.current).toEqual({ owner: undefined, asking: true });
  await waitFor(() => expect(first.current).toEqual({ owner: "Carlos M.", asking: false }));

  vi.mocked(fetchPhoneLink).mockResolvedValueOnce({ linkedBy: null });
  const second = linkedPhone();
  expect(second.current.owner).toBeUndefined();
  await waitFor(() => expect(second.current).toEqual({ owner: undefined, asking: false }));
});

it("does not stop the person when the server does not answer", async () => {
  vi.mocked(fetchPhoneLink).mockRejectedValueOnce(new Error("offline"));
  client.clear();
  const phone = linkedPhone();
  await waitFor(() => expect(phone.current).toEqual({ owner: undefined, asking: false }));
});
