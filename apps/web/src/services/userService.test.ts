import { afterEach, describe, expect, it, vi } from "vitest";
import type { UserInput } from "../model/user";
import { setApiBaseUrl } from "./apiClient";
import { createUser, fetchMe, fetchUsers, resetUserPassword, updateUser } from "./userService";

const auth = { Accept: "application/json", Authorization: "Bearer t" };
const json = { ...auth, "Content-Type": "application/json" };
const input: UserInput = { name: "Luis Mena", email: "luis@fleet.ec", role: "DRIVER", canShareLinks: false, vehicleIds: ["v1"] };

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
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/users", { headers: auth });
  });

  it("reads the signed-in user with GET /v1/me", async () => {
    const me = { userId: "u1", name: "Ana", role: "ACCOUNT_ADMIN", plan: "PERSONAL", accountStatus: "ACTIVE", canShareLinks: true };
    const fetchMock = mockFetch(me);
    await expect(fetchMe("t")).resolves.toEqual(me);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/me", { headers: auth });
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
});
