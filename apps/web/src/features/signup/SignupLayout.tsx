import type { ReactNode } from "react";
import { Brand } from "../../shell/Brand";
import { ThemeButton } from "../../shell/ThemeButton";
import { SIGN_IN_URL } from "./plans";

const STEPS = ["Account", "GPS device", "Summary", "Payment"];

// Header and stepper of the Figma landing page "Sign up flow" (D1-D4, M1-M4).
export function SignupLayout({ step, signIn = false, children }: { step: number; signIn?: boolean; children: ReactNode }) {
  return (
    <div className="fp-signup">
      <header className="fp-signup__header">
        <Brand />
        <span>
          <ThemeButton />
          {signIn && (
            <>
              <small>Already have an account?</small>
              <a href={SIGN_IN_URL}>Sign in</a>
            </>
          )}
        </span>
      </header>
      <ol className="fp-stepper" aria-label="Sign up steps">
        {STEPS.map((label, i) => (
          <li key={label} className={i < step ? "is-done" : i === step ? "is-current" : undefined} aria-current={i === step ? "step" : undefined}>
            <span aria-hidden="true">{i < step ? "✓" : i + 1}</span>
            {label}
          </li>
        ))}
      </ol>
      {children}
    </div>
  );
}
