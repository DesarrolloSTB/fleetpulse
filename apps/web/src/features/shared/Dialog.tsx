import { useLayoutEffect, useRef, type ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";

export interface DialogProps {
  title: string;
  /** Escape or a tap outside. */
  onClose: () => void;
  /** Buttons that stay in place while the content scrolls. */
  actions: ReactNode;
  children: ReactNode;
}

/** The shared window (FTW-285). The browser closes it with Escape, keeps the focus inside and gives it back. */
export function Dialog({ title, onClose, actions, children }: DialogProps) {
  const ref = useRef<HTMLDialogElement>(null);

  useLayoutEffect(() => {
    const dialog = ref.current!;
    dialog.showModal();
    return () => dialog.close();
  }, []);

  function closed() {
    // StrictMode closes and opens the window again before this event arrives.
    if (ref.current?.open) return;
    onClose();
  }

  return (
    <dialog
      ref={ref}
      className="fp-dialog"
      aria-label={title}
      onClose={closed}
      // Only the backdrop is the <dialog> itself: the panel covers the rest.
      onClick={(event) => event.target === ref.current && ref.current.close()}
    >
      <div className="fp-panel fp-glass" ref={liquidGlass}>
        <h2 className="fp-panel__title">{title}</h2>
        <div className="fp-dialog__content">{children}</div>
        <div className="fp-panel__actions">{actions}</div>
      </div>
    </dialog>
  );
}
