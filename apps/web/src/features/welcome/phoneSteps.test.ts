import { beforeEach, describe, expect, it, vi } from "vitest";
import { phoneGpsService as gps } from "../../services/phoneGpsService";
import { askPhone, missingSteps } from "./phoneSteps";
import { stepsFor } from "./steps";

vi.mock("../../services/phoneGpsService", () => ({
  phoneGpsService: {
    isAvailable: vi.fn(() => true), checkPermissions: vi.fn(), status: vi.fn(),
    requestPermissions: vi.fn(), askBattery: vi.fn(), openAutostart: vi.fn(),
  },
}));
const phone = vi.mocked(gps);
const status = { available: true, linked: false, state: "idle" } as const;
const ids = (...args: Parameters<typeof stepsFor>) => stepsFor(...args).map(({ id }) => id);

describe("what the phone still needs", () => {
  beforeEach(() => vi.clearAllMocks());

  it("asks nothing where the app cannot be a GPS", async () => {
    phone.isAvailable.mockReturnValueOnce(false);
    expect(await missingSteps()).toEqual([]);
    expect(phone.status).not.toHaveBeenCalled();
  });

  it("lists only what is missing", async () => {
    phone.checkPermissions.mockResolvedValue({ location: "granted", notifications: "prompt" });
    phone.status.mockResolvedValue({ ...status, needsBattery: true, needsAutostart: false } as never);
    expect(await missingSteps()).toEqual(["notifications", "battery"]);
  });

  it("asks for one permission at a time", async () => {
    await askPhone("location");
    expect(phone.requestPermissions).toHaveBeenCalledExactlyOnceWith(["location"]);
  });

  it.each([["battery", "askBattery"], ["maker", "openAutostart"]] as const)("waits for the user to come back from the %s setting", async (step, call) => {
    vi.useFakeTimers();
    const focused = vi.spyOn(document, "hasFocus").mockReturnValue(false);
    const back = vi.fn();
    void askPhone(step).then(back);
    await vi.advanceTimersByTimeAsync(5_000);
    expect(phone[call]).toHaveBeenCalledOnce();
    expect(back).not.toHaveBeenCalled();
    focused.mockReturnValue(true);
    await vi.advanceTimersByTimeAsync(600);
    expect(back).toHaveBeenCalledOnce();
    vi.useRealTimers();
  });
});

describe("windows of each kind of user", () => {
  it("shows a driver only the permissions that are missing", () => {
    const driver = { role: "DRIVER", plan: "FLEET" } as const;
    expect(ids(driver, ["location", "maker"])).toEqual(["driver", "location", "maker", "driverReady"]);
    expect(ids(driver, [])).toEqual(["driver", "driverReady"]);
  });

  it("never asks the others for permissions", () => {
    const all = ["location", "notifications", "battery", "maker"] as const;
    for (const user of [{ role: "ACCOUNT_ADMIN", plan: "BUSINESS" }, { role: "ACCOUNT_ADMIN", plan: "PERSONAL" }, { role: "VEHICLE_OWNER", plan: "FLEET" }] as const) {
      expect(stepsFor(user, all).some(({ ask }) => ask)).toBe(false);
    }
    // Personal has no routes, so it gets no alert about them.
    expect(ids({ role: "ACCOUNT_ADMIN", plan: "PERSONAL" }, all)).toEqual(["personal", "source", "personalAlerts", "personalReady"]);
  });
});
