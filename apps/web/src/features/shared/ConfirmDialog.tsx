import type { ReactNode } from "react";
import { Button } from "@fleetpulse/ui";
import { Dialog } from "./Dialog";
import { useTexts } from "./language";
import { SHARED_TEXTS } from "./texts";

export interface ConfirmDialogProps {
  title: string;
  message: string;
  confirmLabel: string;
  /** With its own words, to go back is the main answer: the action would surprise the person (FTW-348). */
  cancelLabel?: string;
  /** Red button, for an action that deletes. */
  danger?: boolean;
  busy?: boolean;
  error?: string | null;
  onConfirm: () => void;
  onCancel: () => void;
  /** More to know before the answer. */
  children?: ReactNode;
}

// One confirmation before an action that changes or deletes data (FTW-199).
export function ConfirmDialog({ title, message, confirmLabel, cancelLabel, danger = false, busy = false, error = null, onConfirm, onCancel, children }: ConfirmDialogProps) {
  const t = useTexts(SHARED_TEXTS);
  return (
    <Dialog
      title={title}
      onClose={onCancel}
      actions={
        <div className="fp-confirm" data-safe={!!cancelLabel}>
          <Button type="button" variant={cancelLabel ? "primary" : "secondary"} disabled={busy} onClick={onCancel}>
            {cancelLabel ?? t.cancel}
          </Button>
          <Button type="button" variant={cancelLabel ? "secondary" : danger ? "danger" : "primary"} disabled={busy} onClick={onConfirm}>
            {confirmLabel}
          </Button>
        </div>
      }
    >
      <p>{message}</p>
      {children}
      {error && (
        <p className="fp-panel__error" role="alert">
          {error}
        </p>
      )}
    </Dialog>
  );
}
