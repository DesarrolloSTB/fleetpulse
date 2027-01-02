import type { ReactNode } from "react";
import "./formRows.css";

/** A group of a side panel: its title, and a card with the rows (FTW-368). */
export function FormGroup({ title, children }: { title: string; children: ReactNode }) {
  return (
    <fieldset className="fp-group">
      <legend>{title}</legend>
      <div className="fp-group__card">{children}</div>
    </fieldset>
  );
}

/** One row: its name at the left and its field at the right. */
export function FormRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <label className="fp-field">
      <span>{label}</span>
      {children}
    </label>
  );
}
