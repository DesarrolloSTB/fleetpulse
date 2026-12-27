import "./rowButton.css";

export interface RowButtonProps {
  icon?: string;
  label: string;
  /** Red, for what turns something off. */
  danger?: boolean;
  disabled?: boolean;
  onClick: () => void;
}

/** One action in a list of rows, as in the settings of a phone (FTW-348). */
export function RowButton({ icon, label, danger, disabled, onClick }: RowButtonProps) {
  return (
    <button type="button" className={`fp-row${danger ? " fp-row--danger" : ""}`} disabled={disabled} onClick={onClick}>
      {icon && <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />}
      {label}
    </button>
  );
}
