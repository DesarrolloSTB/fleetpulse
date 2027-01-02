import { useId } from "react";
import moreIcon from "../../assets/more.svg";
import "./rowMenu.css";

export interface RowAction {
  label: string;
  run: () => void;
  /** Red, for an action that deletes. */
  danger?: boolean;
}

/** The three dots of a row, with what else can be done with it. */
export function RowMenu({ label, actions }: { label: string; actions: RowAction[] }) {
  const menu = useId();
  return (
    <>
      <button type="button" className="fp-dots" aria-label={label} popoverTarget={menu}>
        <span className="fp-icon" style={{ maskImage: `url("${moreIcon}")` }} aria-hidden="true" />
      </button>
      <div className="fp-menu" id={menu} popover="auto">
        {actions.map(({ label: name, run, danger }) => (
          <button key={name} type="button" data-danger={danger} popoverTarget={menu} popoverTargetAction="hide" onClick={run}>
            {name}
          </button>
        ))}
      </div>
    </>
  );
}
