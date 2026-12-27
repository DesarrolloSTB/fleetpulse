import { ConfirmDialog } from "../shared/ConfirmDialog";
import { pathLabel } from "../routes/routeDraft";
import { useLanguage } from "../shared/language";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { TRIP_TEXTS } from "./texts";
import { errorMessage, farWarning } from "./tripCard";
import { useTripAction } from "./useTrips";
import type { TripStep } from "./vehicleTrips";

export interface Question {
  step: TripStep;
  action: "start" | "arrive" | "cancel";
}

export interface TripQuestionProps {
  accessToken: string;
  question: Question;
  position: [number, number] | null;
  onClose: () => void;
}

// View: asks before a trip starts, arrives or is canceled.
export function TripQuestion({ accessToken, question, position, onClose }: TripQuestionProps) {
  const [language] = useLanguage();
  const run = useTripAction(accessToken, onClose);
  const { step, action } = question;
  const { startTrip, markArrived, cancelTrip } = TRIP_TEXTS[language];
  const title = { start: startTrip, arrive: markArrived, cancel: cancelTrip }[action];
  const far = action === "cancel" ? null : farWarning(step.trip, position, language);
  return (
    <ConfirmDialog
      title={title}
      message={TRIP_DIALOG_TEXTS[language].questions[action](pathLabel(step.trip), step.list.vehiclePlate) + (far ? ` ${far}.` : "")}
      confirmLabel={title}
      busy={run.isPending}
      error={run.error && errorMessage(run.error, language)}
      onCancel={onClose}
      onConfirm={() => run.mutate(question)}
    />
  );
}
