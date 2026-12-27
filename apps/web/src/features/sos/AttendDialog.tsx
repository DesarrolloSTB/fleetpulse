import type { Alert } from "../../model/alert";
import { attendSos } from "../../services/sosService";
import { useTexts } from "../shared/language";
import { NoteDialog } from "../shared/NoteDialog";
import { SOS_TEXTS } from "./texts";

export interface AttendDialogProps {
  accessToken: string;
  alert: Alert;
  plate: string;
  onClose: () => void;
}

/** The admin closes the SOS with a note. */
export function AttendDialog({ accessToken, alert, plate, onClose }: AttendDialogProps) {
  const t = useTexts(SOS_TEXTS);
  return (
    <NoteDialog
      title={t.attendTitle(plate)}
      question={t.question}
      action={t.attend}
      maxLength={500}
      alreadyDone={409}
      save={(note) => attendSos(accessToken, alert.id, note)}
      onClose={onClose}
    />
  );
}
