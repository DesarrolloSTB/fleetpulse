import { useCallback, useEffect, useRef, useState } from "react";
import { useSession } from "../../auth/useSession";
import { getApiBaseUrl } from "../../services/apiClient";
import { phoneGpsService as gps, type PhoneGpsPermissions, type PhoneGpsStatus } from "../../services/phoneGpsService";
import { askPhone } from "../welcome/phoneSteps";

const granted = (permissions: PhoneGpsPermissions) =>
  permissions.location === "granted" && permissions.notifications === "granted";

const message = (cause: unknown) => cause instanceof Error ? cause.message : String(cause);

export function usePhoneGps() {
  const { accessToken } = useSession();
  const available = gps.isAvailable();
  const [status, setStatus] = useState<PhoneGpsStatus | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const running = useRef(false);
  const latest = useRef(0);

  /** An old answer never replaces a newer one. */
  const refresh = useCallback(() => {
    const id = ++latest.current;
    return gps.status().then(
      (next) => { if (id === latest.current) setStatus(next); },
      (cause) => { if (id === latest.current) setError(message(cause)); },
    );
  }, []);

  useEffect(() => {
    if (!available) return;
    void refresh();
    function onVisibility() {
      if (document.visibilityState === "visible") void refresh();
    }
    document.addEventListener("visibilitychange", onVisibility);
    return () => document.removeEventListener("visibilitychange", onVisibility);
  }, [available, refresh]);

  async function run(action: () => Promise<unknown>) {
    if (!available || running.current) return;
    running.current = true;
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (cause) {
      setError(message(cause));
    } finally {
      await refresh();
      running.current = false;
      setBusy(false);
    }
  }

  function jwt() {
    if (!accessToken) throw new Error("SIGN_IN");
    return accessToken;
  }

  async function start() {
    if (!granted(await gps.checkPermissions()) && !granted(await gps.requestPermissions())) {
      throw new Error("PERMISSIONS");
    }
    return gps.start();
  }

  return {
    available, status, busy, error,
    /** The person already said yes: the phone starts to send at once. */
    link: (vehicleId: string, plate: string) =>
      run(async () => {
        await gps.link(vehicleId, plate, jwt(), getApiBaseUrl());
        return start();
      }),
    unlink: () => run(() => gps.unlink(jwt())),
    start: () => run(start),
    stop: () => run(gps.stop),
    /** Waits for the answer of the driver, so the new status already has it. */
    askBattery: () => run(() => askPhone("battery")),
    openAutostart: () => run(gps.openAutostart),
  };
}
