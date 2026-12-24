import { Button, liquidGlass } from "@fleetpulse/ui";

export interface ConfirmDialogProps {
  title: string;
  message: string;
  confirmLabel: string;
  busy?: boolean;
  error?: string | null;
  onConfirm: () => void;
  onCancel: () => void;
}

// One confirmation before an action that changes or deletes data (FTW-199).
export function ConfirmDialog({ title, message, confirmLabel, busy = false, error = null, onConfirm, onCancel }: ConfirmDialogProps) {
  return (
    <section className="fp-panel fp-glass" ref={liquidGlass} role="dialog" aria-label={title}>
      <h2 className="fp-panel__title">{title}</h2>
      <p>{message}</p>
      {error && (
        <p className="fp-panel__error" role="alert">
          {error}
        </p>
      )}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" disabled={busy} onClick={onCancel}>
          Cancel
        </Button>
        <Button type="button" disabled={busy} onClick={onConfirm}>
          {confirmLabel}
        </Button>
      </div>
    </section>
  );
}
