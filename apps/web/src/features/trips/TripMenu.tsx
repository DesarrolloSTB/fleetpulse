import type { TripAction } from "./useTrips";
import { moved, type TripStep } from "./vehicleTrips";

export interface TripMenuProps {
  step: TripStep;
  onAction: (step: TripStep, action: TripAction) => void;
  onShare: (step: TripStep) => void;
}

/** What else the admin can do with one trip. */
export function TripMenu({ step, onAction, onShare }: TripMenuProps) {
  const { trip } = step;
  const menu = `trip-menu-${trip.id}`;
  const waits = trip.status === "PLANNED";
  const items: [label: string, run: () => void][] = [
    ...(trip.customerId ? [["Share link", () => onShare(step)] as [string, () => void]] : []),
    ...(waits && moved(step, -1) ? [["Do it before", () => onAction(step, "up")] as [string, () => void]] : []),
    ...(waits && moved(step, 1) ? [["Do it later", () => onAction(step, "down")] as [string, () => void]] : []),
    ["Cancel trip", () => onAction(step, "cancel")],
  ];
  return (
    <>
      <button type="button" className="fp-button fp-button--secondary" popoverTarget={menu}>
        More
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
