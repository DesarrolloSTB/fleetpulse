import { ApiError } from "../../services/apiClient";
import type { Language } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";

/** Why the trip was not added, in the words of the person. */
export function planTripError(error: unknown, language: Language): string {
  const t = TRIP_DIALOG_TEXTS[language];
  switch (error instanceof ApiError ? error.code : undefined) {
    case "VEHICLE_NOT_FOUND":
    case "CUSTOMER_NOT_FOUND":
    case "ROUTE_NOT_FOUND":
      return t.notFound;
    case "ROLE_NOT_ALLOWED":
      return t.notAllowed;
    case "PLAN_NOT_ALLOWED":
      return t.planNotAllowed;
    case "ACCOUNT_READ_ONLY":
      return SHARED_TEXTS[language].readOnly;
    default:
      return t.notAdded;
  }
}
