import { useEffect, useRef, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { Me } from "../../model/user";
import { liveMap } from "../map/liveMap";
import { prepareFlight } from "../opening/flight";
import { calm } from "../opening/motion";
import { useLanguage } from "../shared/language";
import { COVER } from "./camera";
import { CityMap } from "./CityMap";
import { askPhone, missingSteps } from "./phoneSteps";
import { Lanes, StepCopy } from "./StepCopy";
import { stepsFor } from "./steps";
import { TEXTS, WORDS } from "./texts";

const LEAVE_MILLIS = 1300;

/** The first time that a user enters: what the app does for them and, for a driver, what the phone needs. */
export function RoleWelcome({ me, onDone }: { me: Me; onDone: () => void }) {
  const [current, setCurrent] = useState(0);
  const [busy, setBusy] = useState(false);
  const [leaving, setLeaving] = useState(false);
  const copy = useRef<HTMLElement>(null);
  const dialog = useRef<HTMLDivElement>(null);
  const missing = useQuery({ queryKey: ["welcomeSteps"], queryFn: missingSteps, staleTime: Infinity, gcTime: 0, retry: false });
  const steps = stepsFor(me, missing.data ?? []);
  const step = steps[current]!;
  const [language] = useLanguage();
  const last = current === steps.length - 1;

  // A screen reader starts here, not in the app below.
  useEffect(() => dialog.current?.focus(), []);

  // The pictures of the map arrive while the user reads: the opening finds them in the cache (FTW-305).
  useEffect(() => {
    if (calm()) return;
    const timer = setInterval(() => {
      if (!liveMap.placed) return;
      clearInterval(timer);
      prepareFlight(liveMap.current!, window.innerWidth, window.innerHeight);
    }, 500);
    return () => clearInterval(timer);
  }, []);

  // Back returns to the previous window. "depth" is how many entries of the history the welcome added, to take them out.
  useEffect(() => {
    const onBack = ({ state }: PopStateEvent) => setCurrent(state?.welcome ?? 0);
    window.addEventListener("popstate", onBack);
    return () => {
      window.removeEventListener("popstate", onBack);
      const depth = window.history.state?.depth;
      if (depth) window.history.go(-depth);
    };
  }, []);

  function show(welcome: number) {
    window.history.pushState({ welcome, depth: (window.history.state?.depth ?? 0) + 1 }, "");
    setCurrent(welcome);
  }

  function next() {
    if (!last) return show(current + 1);
    // Back to the city of the sign-in: the opening goes on from it.
    setLeaving(true);
    setTimeout(onDone, LEAVE_MILLIS);
  }

  async function press() {
    if (step.ask) {
      setBusy(true);
      // A "no" is also an answer: the app asks again when the driver presses Start.
      await askPhone(step.ask).catch(() => undefined);
      setBusy(false);
    }
    next();
  }

  return (
    <div ref={dialog} tabIndex={-1} className="fp-welcome" role="dialog" aria-modal="true" aria-label="Welcome" data-phase={leaving ? "leaving" : "steps"} data-night={step.scene.night}>
      <CityMap scene={leaving ? COVER : step.scene} copy={copy} />
      <header className="fp-welcome__top">
        <Lanes count={steps.length} current={current} />
        {!last && <button type="button" className="fp-welcome__skip" disabled={busy} onClick={() => show(steps.length - 1)}>{WORDS[language].skip}</button>}
      </header>
      <StepCopy ref={copy} step={step} language={language} name={me.name.split(" ")[0]}>
        <Button type="button" disabled={busy || missing.isLoading} onClick={() => void press()}>{TEXTS[language][step.id][2]}</Button>
        <button type="button" className="fp-welcome__skip" hidden={!step.ask} disabled={busy} onClick={next}>{WORDS[language].later}</button>
      </StepCopy>
    </div>
  );
}
