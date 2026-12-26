import { phoneGpsService as gps } from "../../services/phoneGpsService";

/** What the phone needs to send the location of the driver. */
export type PhoneStep = "location" | "notifications" | "battery" | "maker";

const wait = (millis: number) => new Promise((resolve) => setTimeout(resolve, millis));

export async function missingSteps(): Promise<PhoneStep[]> {
  if (!gps.isAvailable()) return [];
  const [permissions, status] = await Promise.all([gps.checkPermissions(), gps.status()]);
  const missing: PhoneStep[] = [];
  if (permissions.location !== "granted") missing.push("location");
  if (permissions.notifications !== "granted") missing.push("notifications");
  if (status.needsBattery) missing.push("battery");
  // The maker does not tell if its setting is already on.
  if (status.needsAutostart) missing.push("maker");
  return missing;
}

/** Opens the question or the setting of the phone, and ends when the user is back in the app. */
export async function askPhone(step: PhoneStep) {
  if (step === "location" || step === "notifications") {
    await gps.requestPermissions([step]);
    return;
  }
  await (step === "battery" ? gps.askBattery() : gps.openAutostart());
  // These two answer at once: the other screen opens a moment later and takes the focus.
  do await wait(600);
  while (!document.hasFocus());
}
