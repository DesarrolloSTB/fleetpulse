import type { ReactNode } from "react";
import { Brand } from "../../shell/Brand";
import { ThemeButton } from "../../shell/ThemeButton";
import { useTexts } from "../shared/language";
import { SIGN_IN_URL } from "./plans";
import { SIGNUP_TEXTS } from "./texts";

// Header and stepper of the Figma landing page "Sign up flow" (D1-D4, M1-M4).
export function SignupLayout({ step, signIn = false, children }: { step: number; signIn?: boolean; children: ReactNode }) {
  const t = useTexts(SIGNUP_TEXTS);
  return (
    <div className="fp-signup">
      <header className="fp-signup__header">
        <Brand />
        <span>
          <ThemeButton />
          {signIn && (
            <>
              <small>{t.haveAccount}</small>
              <a href={SIGN_IN_URL}>{t.signIn}</a>
            </>
          )}
        </span>
      </header>
      <main>
        <ol className="fp-stepper" aria-label={t.stepsLabel}>
          {t.steps.map((label, i) => (
            <li key={label} className={i < step ? "is-done" : i === step ? "is-current" : undefined} aria-current={i === step ? "step" : undefined}>
              <span aria-hidden="true">{i < step ? "✓" : i + 1}</span>
              {label}
            </li>
          ))}
        </ol>
        {children}
      </main>
    </div>
  );
}
