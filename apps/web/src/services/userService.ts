import type { Me, SignupInput, SignupResult, TemporaryPassword, User, UserInput } from "../model/user";
import { apiDelete, apiGet, apiPost, apiPut } from "./apiClient";

// Users of the account (FTW-117 in core-api, FTW-177 here). Only the account admin can call them.

/** GET /api/v1/users: drivers and vehicle owners of the account. */
export function fetchUsers(accessToken: string): Promise<User[]> {
  return apiGet<User[]>("/v1/users", accessToken);
}

/** POST /api/v1/users: the answer has the temporary password, only this once. */
export function createUser(accessToken: string, input: UserInput): Promise<User> {
  return apiPost<User>("/v1/users", accessToken, input);
}

/** PUT /api/v1/users/{id}: the role cannot change. */
export function updateUser(accessToken: string, id: string, input: UserInput): Promise<User> {
  return apiPut<User>(`/v1/users/${id}`, accessToken, input);
}

/** POST /api/v1/users/{id}/reset-password: a new temporary password, shown once. */
export function resetUserPassword(accessToken: string, id: string): Promise<TemporaryPassword> {
  return apiPost<TemporaryPassword>(`/v1/users/${id}/reset-password`, accessToken, undefined);
}

/** DELETE /api/v1/users/{id}: the person cannot sign in any more, and their vehicles stay. */
export function deleteUser(accessToken: string, id: string): Promise<void> {
  return apiDelete<void>(`/v1/users/${id}`, accessToken);
}

/** GET /api/v1/me: role, plan and account status of the signed-in user (FTW-180). */
export function fetchMe(accessToken: string): Promise<Me> {
  return apiGet<Me>("/v1/me", accessToken);
}

/** POST /api/v1/signup (FTW-184): public, creates the account in PENDING_PAYMENT. Called once. */
export function signup(input: SignupInput): Promise<SignupResult> {
  return apiPost<SignupResult>("/v1/signup", "", input);
}
