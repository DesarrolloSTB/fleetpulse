import type { components } from "@fleetpulse/api-contract";

export type User = components["schemas"]["User"];
// canStopEngine is left out: the engine stop is a future proposal and the API default is false.
export type UserInput = Omit<components["schemas"]["UserInput"], "canStopEngine" | "canShareLinks">;
export type TemporaryPassword = components["schemas"]["TemporaryPassword"];
