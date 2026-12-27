import { useTexts } from "../shared/language";
import { TRIP_TEXTS } from "./texts";
import type { TripAction } from "./useTrips";
import { moved, type TripStep } from "./vehicleTrips";

export interface TripMenuProps {
  step: TripStep;
  onAction: (step: TripStep, action: TripAction) => void;
  /** Only for who can share links. */
  onShare?: (step: TripStep) => void;
}

/** What else can be done with one trip. */
export function TripMenu({ step, onAction, onShare }: TripMenuProps) {
  const t = useTexts(TRIP_TEXTS);
  const { trip } = step;
  const menu = `trip-menu-${trip.id}`;
  const waits = trip.status === "PLANNED";
  const items: [label: string, run: () => void][] = [
    ...(trip.customerId && onShare ? [[t.shareLink, () => onShare(step)] as [string, () => void]] : []),
    ...(waits && moved(step, -1) ? [[t.doBefore, () => onAction(step, "up")] as [string, () => void]] : []),
    ...(waits && moved(step, 1) ? [[t.doLater, () => onAction(step, "down")] as [string, () => void]] : []),
    [t.cancelTrip, () => onAction(step, "cancel")],
  ];
  return (
    <>
      <button type="button" className="fp-button fp-button--secondary" popoverTarget={menu}>
        {t.moreActions}
      </button>
      <div className="fp-menu" id={menu} popover="auto">
        {items.map(([label, run]) => (
          <button key={label} type="button" popoverTarget={menu} popoverTargetAction="hide" onClick={run}>
            {label}
          </button>
        ))}
      </div>
    </>
  );
}
