import { useEffect, useRef, useState } from "react";
import { Wordmark } from "@fleetpulse/ui";
import { SHELL_TEXTS } from "../../shell/texts";
import { useTexts } from "../shared/language";
import { playOpening, type OpeningKind, type OpeningPhase } from "./playOpening";

export interface OpeningProps {
  kind: OpeningKind;
  /** The user is known: the app is behind. */
  ready?: boolean;
  /** The live map is what the user sees next. */
  flies?: boolean;
  onDone?: () => void;
}

/** While the app loads: the logo, and then the camera goes through its F to the live map (FTW-301). */
export function Opening({ kind, ready = false, flies = false, onDone }: OpeningProps) {
  const t = useTexts(SHELL_TEXTS);
  const box = useRef<HTMLDivElement>(null);
  const [phase, setPhase] = useState<OpeningPhase>("wait");
  const last = useRef({ ready, flies, onDone });
  useEffect(() => {
    last.current = { ready, flies, onDone };
  });
  useEffect(
    () =>
      playOpening(box.current!, {
        kind,
        isReady: () => last.current.ready,
        canFly: () => last.current.flies,
        show: setPhase,
        onDone: () => last.current.onDone?.(),
      }),
    [kind],
  );
  return (
    <div ref={box} className="fp-opening" data-kind={kind} data-phase={phase}>
      <canvas />
      <canvas />
      <Wordmark />
      <p role="status">{ready ? t.gettingVehicles : t.signingIn}</p>
    </div>
  );
}
