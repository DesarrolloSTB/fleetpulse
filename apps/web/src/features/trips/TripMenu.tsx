import moreIcon from "../../assets/more.svg";
import { useTexts } from "../shared/language";
import { TRIP_TEXTS } from "./texts";
import type { CardAction } from "./useTrips";
import { moved, type TripStep } from "./vehicleTrips";

export interface TripMenuProps {
  step: TripStep;
  /** Without it the trip already ended. */
  onAction?: (step: TripStep, action: CardAction) => void;
  /** Only for the admin (FTW-361). */
  onChange?: (step: TripStep) => void;
  /** Only for who can share links. */
  onShare?: (step: TripStep) => void;
}

/** What else can be done with one trip. */
export function TripMenu({ step, onAction, onChange, onShare }: TripMenuProps) {
  const t = useTexts(TRIP_TEXTS);
  const { trip } = step;
  const menu = `trip-menu-${trip.id}`;
  const waits = trip.status === "PLANNED";
  const act = (action: CardAction) => () => onAction?.(step, action);
  const items: [label: string, run: () => void, shown: unknown][] = [
    [t.shareLink, () => onShare?.(step), trip.customerId && onShare],
    [t.changeTrip, () => onChange?.(step), onChange],
    [t.doBefore, act("up"), waits && moved(step, -1)],
    [t.doLater, act("down"), waits && moved(step, 1)],
    [t.cancelTrip, act("cancel"), onAction],
  ];
  return (
    <>
      <button type="button" className="fp-dots" aria-label={t.moreActions} popoverTarget={menu}>
        <span className="fp-icon" style={{ maskImage: `url("${moreIcon}")` }} aria-hidden="true" />
      </button>
      <div className="fp-menu" id={menu} popover="auto">
        {items.filter(([, , shown]) => shown).map(([label, run]) => (
          <button key={label} type="button" popoverTarget={menu} popoverTargetAction="hide" onClick={run}>
            {label}
          </button>
        ))}
      </div>
    </>
  );
}
