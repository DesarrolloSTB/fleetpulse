import { useEffect, useRef, useState } from "react";
import { Button, liquidGlass, Wordmark } from "@fleetpulse/ui";
import { COVER } from "./camera";
import { CityMap } from "./CityMap";
import type { Seed } from "./drawSeed";
import { savedLanguage, saveLanguage } from "./memory";
import { Lanes, StepCopy } from "./StepCopy";
import { INTRO } from "./steps";
import { WORDS, type Language } from "./texts";

const LOGO_MILLIS = 1500;
const STEP_MILLIS = 5400;
const LEAVE_MILLIS = 900;

/** Before the first sign-in: the logo builds itself over the city and its square becomes a truck. */
export function Intro({ onSignIn }: { onSignIn: () => void }) {
  const [phase, setPhase] = useState<"logo" | "flight" | "steps" | "leaving">("logo");
  const [seed, setSeed] = useState<Seed | null>(null);
  const [current, setCurrent] = useState(0);
  const [language, setLanguage] = useState<Language>(savedLanguage);
  const copy = useRef<HTMLElement>(null);
  const logo = useRef<HTMLDivElement>(null);
  const step = INTRO[current]!;

  useEffect(() => {
    if (phase === "logo") {
      const timer = setTimeout(() => {
        const dot = logo.current!.querySelector(".fp-wordmark__dot")!.getBoundingClientRect();
        setSeed({ x: dot.x + dot.width / 2, y: dot.y + dot.height / 2, size: dot.height });
        setPhase("flight");
      }, LOGO_MILLIS);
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
      <CityMap
        scene={phase === "logo" || phase === "leaving" ? COVER : step.scene}
        copy={copy}
        seed={phase === "flight" || (phase === "steps" && current === 0) ? seed : null}
        onLand={() => setPhase("steps")}
      />
      <div className="fp-welcome__logo" ref={logo}><Wordmark /></div>
      <header className="fp-welcome__top">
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
