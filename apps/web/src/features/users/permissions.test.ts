import { describe, expect, it } from "vitest";
import type { Me } from "../../model/user";
import { isAboard, sharingOf } from "./permissions";

const owner: Me = { userId: "u1", accountId: "a1", name: "Olga", role: "VEHICLE_OWNER", plan: "FLEET", accountStatus: "ACTIVE", canShareLinks: true };

describe("permissions", () => {
  it("lets the admin send every link, and each user only the ones that the admin turned on", () => {
    expect(sharingOf({ ...owner, role: "ACCOUNT_ADMIN", canShareLinks: false })).toEqual({ customer: true, personal: true });
    expect(sharingOf(owner)).toEqual({ customer: false, personal: true });
    expect(sharingOf({ ...owner, role: "DRIVER", canShareCustomer: true, canShareLinks: false })).toEqual({ customer: true, personal: false });
  });

  it("puts aboard the owner who also drives and the person of a Personal plan", () => {
    expect(isAboard(owner)).toBe(false);
    expect(isAboard({ ...owner, alsoDrives: true })).toBe(true);
    expect(isAboard({ ...owner, role: "ACCOUNT_ADMIN", plan: "PERSONAL" })).toBe(true);
    expect(isAboard({ ...owner, role: "ACCOUNT_ADMIN", alsoDrives: true })).toBe(false);
  });
});
