import type { Language } from "./dateTime";

export type Status = "online" | "parked" | "stopped" | "offline" | "no-data" | "alert";

export interface StatusBadgeProps {
  status: Status;
  /** Text to show. Defaults to the status name (for example "Online"). */
  label?: string;
  language?: Language;
}

// NFR-05: a status is never shown by color alone, it also has an icon and a text.
const STATUS = {
  online: { icon: "●", en: "Online", es: "En línea" },
  parked: { icon: "■", en: "Parked", es: "Estacionado" },
  stopped: { icon: "Ⅱ", en: "Tracking stopped", es: "Rastreo detenido" },
  offline: { icon: "○", en: "No signal", es: "Sin señal" },
  "no-data": { icon: "–", en: "No data", es: "Sin datos" },
  alert: { icon: "!", en: "Alert", es: "Alerta" },
} as const;

export function StatusBadge({ status, label, language = "en" }: StatusBadgeProps) {
  const { icon, [language]: text } = STATUS[status];
  return (
    <span className={`fp-badge fp-badge--${status}`}>
      {/* The icon is decorative: screen readers read only the text. */}
      <span aria-hidden="true">{icon}</span>
      {label ?? text}
    </span>
  );
}
