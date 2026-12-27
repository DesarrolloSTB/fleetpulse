import { useState } from "react";
import checkIcon from "../../assets/check.svg";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { placeLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { SlideToConfirm } from "../shared/SlideToConfirm";
import { TRIP_DIALOG_TEXTS } from "./dialogTexts";
import { errorMessage, farWarning } from "./tripCard";
import { useTripAction } from "./useTrips";
import type { TripStep } from "./vehicleTrips";
import "./arriveSlide.css";

export interface ArriveSlideProps {
  accessToken: string;
  /** The trip of now. Without it, only the arrival that was just marked. */
  step?: TripStep;
  position: [number, number] | null;
}

// View: slide to mark the arrival (FTW-348). At the destination it is enough. Far away, or without a position, it asks.
export function ArriveSlide({ accessToken, step, position }: ArriveSlideProps) {
  const [language] = useLanguage();
  const t = TRIP_DIALOG_TEXTS[language];
  const [asking, setAsking] = useState(false);
  const [arrived, setArrived] = useState<string>();
  const run = useTripAction(accessToken, () => setAsking(false));

  if (!step)
    return arrived ? (
      <p className="fp-arrived" role="status">
        <span className="fp-icon" style={{ maskImage: `url("${checkIcon}")` }} aria-hidden="true" />
        {t.arrivedAt(arrived)}
      </p>
    ) : null;

  const place = placeLabel(step.trip.destination);
  const far = farWarning(step.trip, position, language);
  const save = () => run.mutate({ step, action: "arrive" }, { onSuccess: () => setArrived(place) });
  return (
    <>
      <SlideToConfirm
        label={t.slide}
        busy={run.isPending && !asking}
        onSlide={position && !far ? save : () => setAsking(true)}
        onPress={() => setAsking(true)}
      />
      {run.error && !asking && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(run.error, language)}
        </p>
      )}
      {asking && (
        <ConfirmDialog
          title={t.arrivedQuestion(place)}
          message={far ? `${far}.` : t.arrivedText}
          confirmLabel={t.arrivedYes}
          cancelLabel={t.arrivedNo}
          busy={run.isPending}
          error={run.error && errorMessage(run.error, language)}
          onCancel={() => setAsking(false)}
          onConfirm={save}
        />
      )}
    </>
  );
}
