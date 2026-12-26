import { useEffect, useRef, useState } from "react";
import { ApiError } from "../../services/apiClient";
import { sendSos } from "../../services/sosService";

export type SosStep = "count" | "sending" | "waiting" | "sent" | "refused";

export const COUNT_SECONDS = 5;
const RETRY_MILLIS = 5_000;

/**
 * The SOS sent from here, by vehicle; null until the server answers. Its red band has no sound: it could put the
 * person in danger.
 */
export const sentHere = new Map<string, string | null>();

/** Trying again does not help: the user or the vehicle is not the right one. */
const isRefused = (error: unknown) => error instanceof ApiError && [400, 403, 404].includes(error.status);

/** View model of one SOS: the count, the request, and trying again until the server answers (FTW-187). */
export function useSendSos(accessToken: string, vehicleId: string) {
  const [sos] = useState(() => ({ clientId: crypto.randomUUID(), sentAt: new Date().toISOString() }));
  const [step, setStep] = useState<SosStep>("count");
  const [left, setLeft] = useState(COUNT_SECONDS);
  const [failed, setFailed] = useState(false);
  // Keycloak can renew the token while the phone has no connection.
  const token = useRef(accessToken);
  useEffect(() => {
    token.current = accessToken;
  }, [accessToken]);

  useEffect(() => {
    if (step !== "count") return;
    const timer = setTimeout(() => (left > 1 ? setLeft(left - 1) : setStep("sending")), 1_000);
    return () => clearTimeout(timer);
  }, [step, left]);

  useEffect(() => {
    if (step !== "sending") return;
    let open = true;
    sentHere.set(vehicleId, null);
    sendSos(token.current, vehicleId, sos).then(
      (alert) => {
        sentHere.set(vehicleId, alert.id);
        if (open) setStep("sent");
      },
      (error: unknown) => {
        const refused = isRefused(error);
        if (refused) sentHere.delete(vehicleId);
        if (!open) return;
        setFailed(true);
        setStep(refused ? "refused" : "waiting");
      },
    );
    return () => {
      open = false;
    };
  }, [step, vehicleId, sos]);

  useEffect(() => {
    if (step !== "waiting") return;
    const again = () => setStep("sending");
    const timer = setTimeout(again, RETRY_MILLIS);
    window.addEventListener("online", again);
    return () => {
      clearTimeout(timer);
      window.removeEventListener("online", again);
    };
  }, [step]);

  return { step, left, failed };
}
