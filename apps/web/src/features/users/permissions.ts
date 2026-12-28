import type { Me, Role, UserInput } from "../../model/user";

export type Permission = "canShareCustomer" | "canShareLinks" | "canAddTrips" | "alsoDrives";

/** The options of each role, with the value of a new user. An admin can do everything (FTW-345). */
export const PERMISSIONS: Record<Role, Partial<Record<Permission, boolean>>> = {
  ACCOUNT_ADMIN: {},
  DRIVER: { canShareCustomer: true, canShareLinks: true, canAddTrips: false },
  VEHICLE_OWNER: { canShareCustomer: false, canShareLinks: true, alsoDrives: false },
};

/** What the form of a user says. It has only the options of the role, so the others are off. */
export function permissionsOf(form: FormData, role: Role): Pick<UserInput, Permission> {
  const admin = role === "ACCOUNT_ADMIN";
  return {
    canShareCustomer: admin || form.has("canShareCustomer"),
    canShareLinks: admin || form.has("canShareLinks"),
    canAddTrips: form.has("canAddTrips"),
    alsoDrives: form.has("alsoDrives"),
  };
}

/** The links that a user can send: the one of a trip for its customer, and the private one of a vehicle. */
export interface Sharing {
  customer: boolean;
  personal: boolean;
}

export const sharingOf = ({ role, canShareCustomer = false, canShareLinks }: Me): Sharing => ({
  customer: role === "ACCOUNT_ADMIN" || canShareCustomer,
  personal: role === "ACCOUNT_ADMIN" || canShareLinks,
});

/** This person travels in the vehicle that they see on the live map: the phone can be its GPS, and there is an SOS button. */
export const isAboard = ({ role, plan, alsoDrives = false }: Me) => plan === "PERSONAL" || (role === "VEHICLE_OWNER" && alsoDrives);
