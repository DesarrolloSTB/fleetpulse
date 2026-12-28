import { useLayoutEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { Button, liquidGlass } from "@fleetpulse/ui";
import { useTexts } from "./language";
import { MapWindow } from "./MapWindow";
import { SHARED_TEXTS } from "./texts";

export interface DialogProps {
  title: string;
  /** Escape, a tap outside, and "Discard" in the question. */
  onClose: () => void;
  /** Buttons that stay in place while the content scrolls. */
  actions: ReactNode;
  children: ReactNode;
  /** Makes the window a form, which asks before it loses what the user wrote. */
  onSubmit?: (event: FormEvent<HTMLFormElement>) => void;
  /** Something changed that is not in a field, such as a place of the map. It asks too. */
  changed?: boolean;
  /** It fills the window, and the rest goes over it. */
  map?: ReactNode;
  /** What the map shows. Each new one takes the fields of a phone out of its way. */
  mapView?: string;
}

/** The shared window (FTW-285). The browser closes it with Escape, keeps the focus inside and gives it back. */
export function Dialog({ title, onClose, actions, children, onSubmit, changed = false, map, mapView = "" }: DialogProps) {
  const t = useTexts(SHARED_TEXTS);
  const ref = useRef<HTMLDialogElement>(null);
  const written = useRef(false);
  const [asking, setAsking] = useState(false);

  // The form is hidden, not removed, while the question is open, so it keeps its text.
  useLayoutEffect(() => {
    if (asking) return;
    const dialog = ref.current!;
    dialog.showModal();
    return () => dialog.close();
  }, [asking]);

  function closed() {
    // StrictMode closes and opens the window again before this event arrives, and a removed window has no ref.
    if (ref.current?.open !== false) return;
    if (written.current || changed) setAsking(true);
    else onClose();
  }

  const content = (
    <>
      <h2 className="fp-panel__title">{title}</h2>
      <div className="fp-dialog__content">{children}</div>
      <div className="fp-panel__actions">{actions}</div>
    </>
  );
  const body = map ? (
    <MapWindow title={title} view={mapView} map={map}>
      {content}
    </MapWindow>
  ) : (
    <div className="fp-panel fp-glass" ref={liquidGlass}>
      {content}
    </div>
  );

  return (
    <>
      <dialog
        ref={ref}
        className={map ? "fp-dialog fp-dialog--map" : "fp-dialog"}
        aria-label={title}
        onClose={closed}
        // Only the backdrop is the <dialog> itself: the panel covers the rest.
        onClick={(event) => event.target === ref.current && ref.current.close()}
      >
        {onSubmit ? (
          <form onChange={() => (written.current = true)} onSubmit={onSubmit}>
            {body}
          </form>
        ) : (
          body
        )}
      </dialog>
      {asking && (
        <Dialog
          title={t.discardTitle}
          onClose={() => setAsking(false)}
          actions={
            <>
              <Button type="button" variant="secondary" onClick={() => setAsking(false)}>
                {t.keepEditing}
              </Button>
              <Button type="button" onClick={onClose}>
                {t.discard}
              </Button>
            </>
          }
        >
          <p>{t.discardText}</p>
        </Dialog>
      )}
    </>
  );
}
