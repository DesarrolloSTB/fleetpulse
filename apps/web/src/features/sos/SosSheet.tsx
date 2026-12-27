import { useEffect, useRef } from "react";
import { Button } from "@fleetpulse/ui";
import { placeLabel } from "../shared/format";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { CallLink, EMERGENCY_PHONE } from "./CallLink";
import { SOS_TEXTS } from "./texts";
import { COUNT_SECONDS, useSendSos } from "./useSendSos";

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

/** The window of an SOS, from the count to the answer. A scared person can touch twice: a touch outside does nothing, and Cancel waits one second. */
export function SosSheet({ accessToken, vehicle, onClose }: SosSheetProps) {
  const t = useTexts(SOS_TEXTS);
  const { cancel, close } = useTexts(SHARED_TEXTS);
  const { step, left, failed } = useSendSos(accessToken, vehicle.id);
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);

  const counting = step === "count";
  const finished = step === "sent" || step === "refused";
  const { title, text } = t.steps[step === "sending" && failed ? "waiting" : step];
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
            <dt>{t.plate}</dt>
            <dd>{vehicle.plate}</dd>
          </div>
          <div>
            <dt>{t.location}</dt>
            <dd>{vehicle.position ? placeLabel({ lat: vehicle.position[0], lon: vehicle.position[1] }) : t.noLocation}</dd>
          </div>
        </dl>
      )}
      <div className="fp-sos-sheet__actions">
        {!counting && (
          <CallLink phone={EMERGENCY_PHONE} danger>
            {t.call(EMERGENCY_PHONE)}
          </CallLink>
        )}
        <Button type="button" variant="secondary" disabled={counting && left === COUNT_SECONDS} onClick={() => dialog.current?.close()}>
          {counting ? cancel : finished ? close : t.stopTrying}
        </Button>
      </div>
    </dialog>
  );
}
