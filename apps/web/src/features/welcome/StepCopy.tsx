import type { ReactNode, Ref } from "react";
import { StepCard } from "./StepCard";
import type { Step } from "./steps";
import type { Language } from "../shared/language";
import { TEXTS, WORDS } from "./texts";

export interface StepCopyProps {
  ref: Ref<HTMLElement>;
  step: Step;
  language: Language;
  name?: string;
  /** Between the card and the title. */
  before?: ReactNode;
  children: ReactNode;
}

/** These two are at the top of the screen, as on a real phone. */
const ON_TOP = ["notification", "clock"];

/** The card, the title, the text and the buttons of a window. The new text opens with the slant of the logo. */
export function StepCopy({ ref, step, language, name = "", before, children }: StepCopyProps) {
  const [title, text] = TEXTS[language][step.id];
  const card = step.card && <StepCard key={step.id} id={step.card} words={WORDS[language]} />;
  const top = ON_TOP.includes(step.card ?? "");
  return (
    <>
      {top && <div className="fp-welcome__sky">{card}</div>}
      <section className="fp-welcome__copy" ref={ref} lang={language}>
        <small className="fp-welcome__credit">© OpenStreetMap</small>
        {!top && card}
        {before}
        <div className="fp-welcome__words" key={step.id + language} aria-live="polite">
          <h1>{title.replace("{name}", name)}</h1>
          <p>{text}</p>
        </div>
        {children}
      </section>
    </>
  );
}

/** One slanted lane for each window, as in the logo. */
export function Lanes({ count, current }: { count: number; current: number }) {
  return (
    <div className="fp-welcome__lanes" role="img" aria-label={`${current + 1} / ${count}`}>
      {Array.from({ length: count }, (_, n) => <i key={n} data-on={n <= current || undefined} />)}
    </div>
  );
}
