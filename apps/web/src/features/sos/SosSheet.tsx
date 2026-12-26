import { useEffect, useRef } from "react";
import { Button } from "@fleetpulse/ui";
import { placeLabel } from "../shared/format";
import { CallLink, EMERGENCY_PHONE } from "./CallLink";
import { COUNT_SECONDS, useSendSos, type SosStep } from "./useSendSos";

export interface SosVehicle {
  id: string;
  plate: string;
  position: [number, number] | null;
}

export interface SosSheetProps {
  accessToken: string;
  vehicle: SosVehicle;
  onClose: () => void;
}

const SENDING = { title: "Sending SOS…", text: "Stay calm, it takes a moment." };
const NOT_SENT = { title: "SOS not sent yet", text: "There is no connection. It keeps trying by itself." };
const TEXTS: Record<SosStep, { title: string; text: string }> = {
  count: { title: "Sending an SOS", text: "Cancel it if you touched the button by mistake." },
  sending: SENDING,
  waiting: NOT_SENT,
  sent: { title: "SOS sent", text: "It arrived. If you need help at once, call 911." },
  refused: { title: "The SOS could not be sent", text: "This vehicle is not assigned to you any more. If you need help, call 911." },
};

/** The window of an SOS, from the count to the answer. A scared person can touch twice: a touch outside does nothing, and Cancel waits one second. */
export function SosSheet({ accessToken, vehicle, onClose }: SosSheetProps) {
  const { step, left, failed } = useSendSos(accessToken, vehicle.id);
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);

  const counting = step === "count";
  const finished = step === "sent" || step === "refused";
  const { title, text } = step === "sending" && failed ? NOT_SENT : TEXTS[step];
  return (
    <dialog ref={dialog} className={`fp-sos-sheet fp-sos-sheet--${step}`} aria-label="SOS" onClose={onClose}>
      <div role="alert">
        <h2>{title}</h2>
        <p>{text}</p>
      </div>
      {counting ? (
        <p className="fp-sos-sheet__count" role="timer">
          <span key={left}>{left}</span>
        </p>
      ) : (
        <dl className="fp-sos-sheet__facts">
          <div>
            <dt>Plate</dt>
            <dd>{vehicle.plate}</dd>
          </div>
          <div>
            <dt>Location</dt>
            <dd>{vehicle.position ? placeLabel({ lat: vehicle.position[0], lon: vehicle.position[1] }) : "Not available"}</dd>
          </div>
        </dl>
      )}
      <div className="fp-sos-sheet__actions">
        {!counting && (
          <CallLink phone={EMERGENCY_PHONE} danger>
            Call 911
          </CallLink>
        )}
        <Button type="button" variant="secondary" disabled={counting && left === COUNT_SECONDS} onClick={() => dialog.current?.close()}>
          {counting ? "Cancel" : finished ? "Close" : "Stop trying"}
        </Button>
      </div>
    </dialog>
  );
}
