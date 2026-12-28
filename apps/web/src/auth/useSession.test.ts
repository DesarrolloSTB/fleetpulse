import { phoneGpsService } from "../services/phoneGpsService";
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

vi.mock("../services/phoneGpsService");

const session = () => renderHook(() => useSession()).result.current;

describe("useSession", () => {
  it("is signed out without a user and asks for the Keycloak redirect", () => {
    expect(session()).toMatchObject({ status: "signedOut", userName: null, accessToken: null, error: null });
    expect(useAutoSignin).toHaveBeenCalled();
  });

  it("is loading while react-oidc-context loads", () => {
    auth.isLoading = true;
    expect(session().status).toBe("loading");
    auth.isLoading = false;
  });

  it("returns the error message", () => {
    auth.error = new Error("boom");
    expect(session()).toMatchObject({ status: "error", error: "Sign in failed: boom" });
    auth.error = undefined;
  });

  it.each([new TypeError("Failed to fetch"), new Error("Bad Gateway (502)")])("says that there is no connection: %s", (error) => {
    auth.error = error;
    expect(session().error).toContain("There is no connection with FleetPulse.");
    auth.error = undefined;
  });

  it("returns the user name and token when signed in", () => {
    auth.isAuthenticated = true;
    auth.user = { access_token: "t", profile: { preferred_username: "ana", email: "ana@example.com" } };
    expect(session()).toMatchObject({ status: "signedIn", userName: "ana", email: "ana@example.com", accessToken: "t" });
  });

  it("waits for phone cleanup before redirecting even if cleanup fails", async () => {
    vi.mocked(phoneGpsService.isAvailable).mockReturnValueOnce(true);
    let fail!: () => void;
    vi.mocked(phoneGpsService.clearSession).mockImplementationOnce(() => new Promise((_, reject) => {
      fail = () => reject(new Error("Cleanup failed"));
    }));
    const logout = session().signOut();
    expect(phoneGpsService.clearSession).toHaveBeenCalledOnce();
    expect(auth.signoutRedirect).not.toHaveBeenCalled();
    fail();
    await logout;
    expect(auth.signoutRedirect).toHaveBeenCalledOnce();
    auth.signoutRedirect.mockClear();
  });

  it("asks Keycloak for its page to change the password", () => {
    session().changePassword();
    expect(auth.signinRedirect).toHaveBeenCalledExactlyOnceWith({ ui_locales: "en", extraQueryParams: { kc_action: "UPDATE_PASSWORD" } });
    auth.signinRedirect.mockClear();
  });

  it("calls the Keycloak redirects", () => {
    const { signIn, signOut } = session();
    signIn();
    signOut();
    expect(auth.signinRedirect).toHaveBeenCalledExactlyOnceWith({ ui_locales: "en" });
    expect(auth.signoutRedirect).toHaveBeenCalledOnce();
  });
});
