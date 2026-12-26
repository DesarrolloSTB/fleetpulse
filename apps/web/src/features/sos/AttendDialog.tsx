import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { Alert } from "../../model/alert";
import { ApiError } from "../../services/apiClient";
import { attendSos } from "../../services/sosService";
import { Dialog } from "../shared/Dialog";

export interface AttendDialogProps {
  accessToken: string;
  alert: Alert;
  plate: string;
  onClose: () => void;
}

/** The admin closes the SOS with a note. */
export function AttendDialog({ accessToken, alert, plate, onClose }: AttendDialogProps) {
  const [note, setNote] = useState("");
  const queryClient = useQueryClient();
  const attend = useMutation({
    mutationFn: () =>
      attendSos(accessToken, alert.id, note.trim()).catch((error: unknown) => {
        // 409: another admin attended it before, so there is nothing left to do.
        if (!(error instanceof ApiError && error.status === 409)) throw error;
      }),
    onSuccess: async () => {
      await Promise.all(["alerts", "fleetSummary"].map((key) => queryClient.invalidateQueries({ queryKey: [key] })));
      onClose();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    attend.mutate();
  };
  return (
    <Dialog
      title={`Attend the SOS of ${plate}`}
      onClose={onClose}
      onSubmit={submit}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={attend.isPending}>
            Mark as attended
          </Button>
        </>
      }
    >
      <label>
        What happened?
        <textarea required maxLength={500} rows={4} value={note} onChange={(event) => setNote(event.target.value)} />
      </label>
      {attend.isError && (
        <p className="fp-panel__error" role="alert">
          Could not save it. Try again.
        </p>
      )}
    </Dialog>
  );
}
