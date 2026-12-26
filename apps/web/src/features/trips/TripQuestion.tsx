import { ConfirmDialog } from "../shared/ConfirmDialog";
import { pathLabel } from "../routes/routeDraft";
import { errorMessage, farWarning } from "./tripCard";
import { useTripAction } from "./useTrips";
import type { TripStep } from "./vehicleTrips";

export interface Question {
  step: TripStep;
  action: "start" | "arrive" | "cancel";
}

const TEXTS: Record<Question["action"], [title: string, message: (path: string, plate: string) => string]> = {
  start: ["Start trip", (path, plate) => `Start the trip ${path} of ${plate}?`],
  arrive: ["Mark as arrived", (path, plate) => `Mark the trip ${path} of ${plate} as arrived?`],
  cancel: ["Cancel trip", (path, plate) => `Cancel the trip ${path} of ${plate}? Its other trips stay.`],
};

export interface TripQuestionProps {
  accessToken: string;
  question: Question;
  position: [number, number] | null;
  onClose: () => void;
}

// View: asks before a trip starts, arrives or is canceled.
export function TripQuestion({ accessToken, question, position, onClose }: TripQuestionProps) {
  const run = useTripAction(accessToken, onClose);
  const { step, action } = question;
  const [title, message] = TEXTS[action];
  const far = action === "cancel" ? null : farWarning(step.trip, position);
  return (
    <ConfirmDialog
      title={title}
      message={message(pathLabel(step.trip), step.list.vehiclePlate) + (far ? ` ${far}.` : "")}
      confirmLabel={title}
      busy={run.isPending}
      error={run.error && errorMessage(run.error)}
      onCancel={onClose}
      onConfirm={() => run.mutate(question)}
    />
  );
}
