import type { Alert } from "../../model/alert";
import { attendSos } from "../../services/sosService";
import { NoteDialog } from "../shared/NoteDialog";

export interface AttendDialogProps {
  accessToken: string;
  alert: Alert;
  plate: string;
  onClose: () => void;
}

/** The admin closes the SOS with a note. */
export function AttendDialog({ accessToken, alert, plate, onClose }: AttendDialogProps) {
  return (
    <NoteDialog
      title={`Attend the SOS of ${plate}`}
      question="What happened?"
      action="Mark as attended"
      maxLength={500}
      alreadyDone={409}
      save={(note) => attendSos(accessToken, alert.id, note)}
      onClose={onClose}
    />
  );
}
