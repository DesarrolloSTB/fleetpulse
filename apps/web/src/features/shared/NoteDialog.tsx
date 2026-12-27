import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { ApiError } from "../../services/apiClient";
import { Dialog } from "./Dialog";
import { useTexts } from "./language";
import { SHARED_TEXTS } from "./texts";

export interface NoteDialogProps {
  title: string;
  question: string;
  action: string;
  maxLength: number;
  save: (note: string) => Promise<unknown>;
  /** The status of the server when another person was first: there is nothing left to do. */
  alreadyDone: number;
  onClose: () => void;
}

/** A window that asks one thing about an alert and saves it. */
export function NoteDialog({ title, question, action, maxLength, save, alreadyDone, onClose }: NoteDialogProps) {
  const t = useTexts(SHARED_TEXTS);
  const [note, setNote] = useState("");
  const queryClient = useQueryClient();
  const saving = useMutation({
    mutationFn: () =>
      save(note.trim()).catch((error: unknown) => {
        if (!(error instanceof ApiError && error.status === alreadyDone)) throw error;
      }),
    onSuccess: async () => {
      await Promise.all(["alerts", "fleetSummary"].map((key) => queryClient.invalidateQueries({ queryKey: [key] })));
      onClose();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    saving.mutate();
  };
  return (
    <Dialog
      title={title}
      onClose={onClose}
      onSubmit={submit}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {t.cancel}
          </Button>
          <Button type="submit" disabled={saving.isPending}>
            {action}
          </Button>
        </>
      }
    >
      <label>
        {question}
        <textarea required maxLength={maxLength} rows={4} value={note} onChange={(event) => setNote(event.target.value)} />
      </label>
      {saving.isError && (
        <p className="fp-panel__error" role="alert">
          {t.notSaved}
        </p>
      )}
    </Dialog>
  );
}
