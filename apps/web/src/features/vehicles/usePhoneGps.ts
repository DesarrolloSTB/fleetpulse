import { useCallback, useEffect, useRef, useState } from "react";
import { useSession } from "../../auth/useSession";
import { getApiBaseUrl } from "../../services/apiClient";
import { phoneGpsService as gps, type PhoneGpsPermissions, type PhoneGpsStatus } from "../../services/phoneGpsService";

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

  const refresh = useCallback(async () => {
    const id = ++latest.current;
    try {
      const next = await gps.status();
      if (id === latest.current) setStatus(next);
    } catch (cause) {
      if (id === latest.current) setError(message(cause));
    }
  }, []);

  useEffect(() => {
    if (!available) return;
    void refresh();
    function onVisibility() {
      if (document.visibilityState === "visible") void refresh();
    }
    document.addEventListener("visibilitychange", onVisibility);
    return () => {
      latest.current++;
      document.removeEventListener("visibilitychange", onVisibility);
    };
  }, [available, refresh]);

  async function run(action: () => Promise<PhoneGpsStatus>) {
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
    if (!accessToken) throw new Error("Sign in to manage the phone link");
    return accessToken;
  }

  return {
    available, status, busy, error,
    link: (vehicleId: string, plate: string) => run(() => gps.link(vehicleId, plate, jwt(), getApiBaseUrl())),
    unlink: () => run(() => gps.unlink(jwt())),
    start: () => run(async () => {
      if (!granted(await gps.checkPermissions()) && !granted(await gps.requestPermissions())) {
        throw new Error("Allow location and notifications to start tracking");
      }
      return gps.start();
    }),
    stop: () => run(gps.stop),
    openAutostart: () => run(gps.openAutostart),
  };
}
