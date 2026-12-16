import type { TemporaryPassword, User, UserInput } from "../model/user";
import { apiGet, apiPost, apiPut } from "./apiClient";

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
