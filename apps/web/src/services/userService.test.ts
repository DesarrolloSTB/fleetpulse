import { afterEach, describe, expect, it, vi } from "vitest";
import type { UserInput } from "../model/user";
import { setApiBaseUrl } from "./apiClient";
import { createUser, deleteUser, fetchMe, fetchUsers, resetUserPassword, signup, updateUser } from "./userService";

const auth = { Accept: "application/json", Authorization: "Bearer t" };
const json = { ...auth, "Content-Type": "application/json" };
const input: UserInput = { name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", canShareLinks: false, canAddTrips: false, alsoDrives: false, vehicleIds: ["v1"] };

function mockFetch(body: unknown) {
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(body), { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
  setApiBaseUrl("http://localhost:8000/api");
  return fetchMock;
}

describe("userService", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("lists the users with GET /v1/users", async () => {
    const fetchMock = mockFetch([input]);
    await expect(fetchUsers("t")).resolves.toEqual([input]);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/users", { headers: auth, signal: expect.any(AbortSignal) });
  });

  it("reads the signed-in user with GET /v1/me", async () => {
    const me = { userId: "u1", name: "Ana", role: "ACCOUNT_ADMIN", plan: "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    const fetchMock = mockFetch(me);
    await expect(fetchMe("t")).resolves.toEqual(me);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/me", { headers: auth, signal: expect.any(AbortSignal) });
  });

  it("creates a user with POST /v1/users", async () => {
    const fetchMock = mockFetch({ ...input, temporaryPassword: "Tq7" });
    await expect(createUser("t", input)).resolves.toMatchObject({ temporaryPassword: "Tq7" });
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/users", {
      method: "POST",
      headers: json,
      body: JSON.stringify(input),
    });
  });

  it("updates a user with PUT /v1/users/{id}", async () => {
    const fetchMock = mockFetch(input);
    await updateUser("t", "u1", input);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/users/u1", {
      method: "PUT",
      headers: json,
      body: JSON.stringify(input),
    });
  });

  it("resets the password with POST and no body", async () => {
    const fetchMock = mockFetch({ temporaryPassword: "Zx9" });
    await expect(resetUserPassword("t", "u1")).resolves.toEqual({ temporaryPassword: "Zx9" });
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/users/u1/reset-password", {
      method: "POST",
      headers: auth,
    });
  });

  it("deletes a user with DELETE /v1/users/{id}", async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetchMock);
    setApiBaseUrl("http://localhost:8000/api");
    await expect(deleteUser("t", "u1")).resolves.toBeUndefined();
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/users/u1", { method: "DELETE", headers: auth });
  });

  it("signs up with POST /v1/signup and no token", async () => {
    const body = { plan: "PERSONAL", accountName: "Ana", adminName: "Ana", email: "ana@mail.ec", password: "secret123", gpsVehicles: 0, phoneVehicles: 1 } as const;
    const fetchMock = mockFetch({ accountId: "a1" });
    await expect(signup(body)).resolves.toEqual({ accountId: "a1" });
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/signup", {
      method: "POST",
      headers: { Accept: "application/json", "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
  });
});
