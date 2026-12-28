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
  action: "start" | "cancel";
}

export interface TripQuestionProps {
  accessToken: string;
  question: Question;
  position: [number, number] | null;
  onClose: () => void;
}

// View: asks before a trip starts or is canceled. The arrival has its slide (ArriveSlide).
export function TripQuestion({ accessToken, question, position, onClose }: TripQuestionProps) {
  const [language] = useLanguage();
  const run = useTripAction(accessToken, onClose);
  const { step, action } = question;
  const { startTrip, cancelTrip } = TRIP_TEXTS[language];
  const title = action === "start" ? startTrip : cancelTrip;
  const far = action === "cancel" ? null : farWarning(step.trip, position, language);
  return (
    <ConfirmDialog
      title={title}
      message={TRIP_DIALOG_TEXTS[language].questions[action](pathLabel(step.trip), step.list.vehiclePlate) + (far ? ` ${far}.` : "")}
      confirmLabel={title}
      danger={action === "cancel"}
      busy={run.isPending}
      error={run.error && errorMessage(run.error, language)}
      onCancel={onClose}
      onConfirm={() => run.mutate(question)}
    />
  );
}
