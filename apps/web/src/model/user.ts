import type { components } from "@fleetpulse/api-contract";

export type User = components["schemas"]["User"];
// canStopEngine is left out: the engine stop is a future proposal and the API default is false.
export type UserInput = Omit<components["schemas"]["UserInput"], "canStopEngine">;
export type TemporaryPassword = components["schemas"]["TemporaryPassword"];
// Role, plan and account status of the signed-in user (GET /v1/me, FTW-180): the only source for menus (FTW-182).
export type Me = components["schemas"]["Me"];
export type Role = Me["role"];
// Sign-up of a new account (POST /v1/signup, FTW-184).
export type SignupInput = components["schemas"]["SignupInput"];
export type SignupResult = components["schemas"]["SignupResult"];
