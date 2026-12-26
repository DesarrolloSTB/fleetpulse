import { useEffect, useRef, useState } from "react";
import { Button, liquidGlass, Wordmark } from "@fleetpulse/ui";
import { calm } from "../opening/motion";
import { COVER } from "./camera";
import { CityMap } from "./CityMap";
import { LOGO_SECONDS } from "./drawLogo";
import { savedLanguage, saveLanguage } from "./memory";
import { Lanes, StepCopy } from "./StepCopy";
import { INTRO } from "./steps";
import { WORDS, type Language } from "./texts";

const STEP_MILLIS = 5400;
const LEAVE_MILLIS = 900;

/** Before the first sign-in: three trucks build the logo, and then the camera goes to the first window. */
export function Intro({ onSignIn }: { onSignIn: () => void }) {
  const [phase, setPhase] = useState<"logo" | "steps" | "leaving">(() => (calm() ? "steps" : "logo"));
  const [current, setCurrent] = useState(0);
  const [language, setLanguage] = useState<Language>(savedLanguage);
  const copy = useRef<HTMLElement>(null);
  const top = useRef<HTMLElement>(null);
  const step = INTRO[current]!;

  useEffect(() => {
    if (phase === "logo") {
      const timer = setTimeout(() => setPhase("steps"), LOGO_SECONDS * 1000);
      return () => clearTimeout(timer);
    }
    if (phase === "steps" && current < INTRO.length - 1) {
      const timer = setTimeout(() => setCurrent(current + 1), STEP_MILLIS);
      return () => clearTimeout(timer);
    }
  }, [phase, current]);

  function leave() {
    setPhase("leaving");
    setTimeout(onSignIn, LEAVE_MILLIS);
  }

  function choose(next: Language) {
    saveLanguage(next);
    setLanguage(next);
  }

  return (
    <main className="fp-welcome" data-phase={phase}>
      <CityMap scene={phase === "steps" ? step.scene : COVER} copy={copy} logo={top} />
      <header className="fp-welcome__top" ref={top}>
        <Wordmark />
        <div className="fp-welcome__languages fp-glass" ref={liquidGlass}>
          {(["en", "es"] as const).map((option) => (
            <button key={option} type="button" aria-pressed={language === option} onClick={() => choose(option)}>
              {option.toUpperCase()}
            </button>
          ))}
        </div>
      </header>
      <button type="button" className="fp-welcome__next" tabIndex={-1} aria-hidden="true" onClick={() => setCurrent((current + 1) % INTRO.length)} />
      <StepCopy ref={copy} step={step} language={language} before={<Lanes count={INTRO.length} current={current} />}>
        <Button type="button" onClick={leave}>{WORDS[language].signIn}</Button>
      </StepCopy>
    </main>
  );
}
