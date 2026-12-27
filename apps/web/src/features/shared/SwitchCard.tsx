import type { ReactNode } from "react";
import "./switchCard.css";
import "./toggle.css";

export interface SwitchCardProps {
  icon: string;
  title: string;
  text: string;
  /** Takes the place of the text. */
  error?: string | null;
  on: boolean;
  disabled?: boolean;
  onChange: (on: boolean) => void;
  /** Another action, under a line, so a finger does not press it in place of the switch. */
  children?: ReactNode;
}

// View: something that is on or off, with what it does (FTW-313, FTW-344).
export function SwitchCard({ icon, title, text, error, on, disabled, onChange, children }: SwitchCardProps) {
  return (
    <div className={`fp-switch${on ? " fp-switch--on" : ""}`}>
      <label>
        <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
        <span className="fp-switch__text">
          <b>{title}</b>
          {error ? <small role="alert">{error}</small> : <small>{text}</small>}
        </span>
        <input type="checkbox" role="switch" className="fp-toggle" checked={on} disabled={disabled} onChange={(event) => onChange(event.target.checked)} />
      </label>
      {children && <div className="fp-switch__more">{children}</div>}
    </div>
  );
}
