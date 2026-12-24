import { afterEach, expect, it, vi } from "vitest";
import { setApiBaseUrl } from "./apiClient";
import { fetchEmergencyContact, saveEmergencyContact } from "./emergencyContactService";

const contact = { name: "Luis", phone: "0990000000", email: "luis@example.com" };

function mockFetch(status: number, body: unknown) {
  setApiBaseUrl("http://localhost:8081/api");
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } }));
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

afterEach(() => vi.unstubAllGlobals());

it("reads the contact, and gives null when there is none", async () => {
  mockFetch(200, contact);
  expect(await fetchEmergencyContact("t")).toEqual(contact);
  mockFetch(404, { code: "CONTACT_NOT_FOUND" });
  expect(await fetchEmergencyContact("t")).toBeNull();
  mockFetch(500, {});
  await expect(fetchEmergencyContact("t")).rejects.toMatchObject({ status: 500 });
});

it("saves the contact with PUT", async () => {
  const fetchMock = mockFetch(200, contact);
  expect(await saveEmergencyContact("t", contact)).toEqual(contact);
  expect(fetchMock.mock.calls[0]?.[0]).toBe("http://localhost:8081/api/v1/account/emergency-contact");
  expect(fetchMock.mock.calls[0]?.[1]).toMatchObject({ method: "PUT", body: JSON.stringify(contact) });
});
