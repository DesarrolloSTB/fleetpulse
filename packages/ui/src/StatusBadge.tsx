export type Status = "online" | "parked" | "stopped" | "offline" | "no-data" | "alert";

export interface StatusBadgeProps {
  status: Status;
  /** Text to show. Defaults to the status name (for example "Online"). */
  label?: string;
}

// NFR-05: a status is never shown by color alone, it also has an icon and a text.
const STATUS = {
  online: { icon: "●", text: "Online" },
  parked: { icon: "■", text: "Parked" },
  stopped: { icon: "Ⅱ", text: "Tracking stopped" },
  offline: { icon: "○", text: "No signal" },
  "no-data": { icon: "–", text: "No data" },
  alert: { icon: "!", text: "Alert" },
} as const;

export function StatusBadge({ status, label }: StatusBadgeProps) {
  const { icon, text } = STATUS[status];
  return (
    <span className={`fp-badge fp-badge--${status}`}>
      {/* The icon is decorative: screen readers read only the text. */}
      <span aria-hidden="true">{icon}</span>
      {label ?? text}
    </span>
  );
}
