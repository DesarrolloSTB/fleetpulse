import { Button } from "@fleetpulse/ui";
import { Dialog } from "./Dialog";
import { useTexts } from "./language";
import { SHARED_TEXTS } from "./texts";

export interface ConfirmDialogProps {
  title: string;
  message: string;
  confirmLabel: string;
  /** Red button, for an action that deletes. */
  danger?: boolean;
  busy?: boolean;
  error?: string | null;
  onConfirm: () => void;
  onCancel: () => void;
}

// One confirmation before an action that changes or deletes data (FTW-199).
export function ConfirmDialog({ title, message, confirmLabel, danger = false, busy = false, error = null, onConfirm, onCancel }: ConfirmDialogProps) {
  const t = useTexts(SHARED_TEXTS);
  return (
    <Dialog
      title={title}
      onClose={onCancel}
      actions={
        <>
          <Button type="button" variant="secondary" disabled={busy} onClick={onCancel}>
            {t.cancel}
          </Button>
          <Button type="button" variant={danger ? "danger" : "primary"} disabled={busy} onClick={onConfirm}>
            {confirmLabel}
          </Button>
        </>
      }
    >
      <p>{message}</p>
      {error && (
        <p className="fp-panel__error" role="alert">
          {error}
        </p>
      )}
    </Dialog>
  );
}
