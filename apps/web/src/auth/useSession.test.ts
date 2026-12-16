import { describe, expect, it, vi } from "vitest";
import { renderHook } from "@testing-library/react";
import { useSession } from "./useSession";

const auth = vi.hoisted(() => ({
  isLoading: false,
  isAuthenticated: false,
  error: undefined as Error | undefined,
  user: undefined as { access_token: string; profile: Record<string, unknown> } | undefined,
  signinRedirect: vi.fn(async () => undefined),
  signoutRedirect: vi.fn(async () => undefined),
}));
const useAutoSignin = vi.hoisted(() => vi.fn());
vi.mock("react-oidc-context", () => ({ useAuth: () => auth, useAutoSignin }));

const session = () => renderHook(() => useSession()).result.current;

describe("useSession", () => {
  it("is signed out without a user and asks for the Keycloak redirect", () => {
    expect(session()).toMatchObject({ status: "signedOut", userName: null, accessToken: null, isAdmin: false, role: null, error: null });
    expect(useAutoSignin).toHaveBeenCalled();
  });

  it("is loading while react-oidc-context loads", () => {
    auth.isLoading = true;
    expect(session().status).toBe("loading");
    auth.isLoading = false;
  });

  it("returns the error message", () => {
    auth.error = new Error("boom");
    expect(session()).toMatchObject({ status: "error", error: "boom" });
    auth.error = undefined;
  });

  it("returns the user name and token when signed in", () => {
    auth.isAuthenticated = true;
    auth.user = { access_token: "t", profile: { preferred_username: "ana" } };
    expect(session()).toMatchObject({ status: "signedIn", userName: "ana", accessToken: "t" });
  });

  it("is admin only when the token has the ACCOUNT_ADMIN realm role", () => {
    const token = (roles: string[]) => `h.${btoa(JSON.stringify({ realm_access: { roles } }))}.s`;
    auth.user = { access_token: token(["ACCOUNT_ADMIN"]), profile: {} };
    expect(session().isAdmin).toBe(true);
    auth.user = { access_token: token(["DRIVER"]), profile: {} };
    expect(session().isAdmin).toBe(false);
  });

  it("reads the role of the user from the token", () => {
    auth.isAuthenticated = true;
    auth.user = { access_token: "t", profile: { preferred_username: "ana", realm_access: { roles: ["DRIVER"] } } };
    expect(session().role).toBe("DRIVER");

    auth.user = { access_token: "t", profile: { preferred_username: "ana", realm_access: { roles: ["offline_access", "VEHICLE_OWNER"] } } };
    expect(session().role).toBe("VEHICLE_OWNER");

    auth.user = { access_token: "t", profile: { preferred_username: "ana" } };
    expect(session().role).toBeNull();
  });

  it("calls the Keycloak redirects", () => {
    const { signIn, signOut } = session();
    signIn();
    signOut();
    expect(auth.signinRedirect).toHaveBeenCalledOnce();
    expect(auth.signoutRedirect).toHaveBeenCalledOnce();
  });
});
