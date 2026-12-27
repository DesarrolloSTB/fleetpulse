import type { Language } from "./dateTime";

export type MapState = "normal" | "parked" | "stopped" | "no-signal" | "speeding" | "engine-on" | "sos";

export interface MapStateDefinition {
  state: MapState;
  icon: string;
  text: string;
  /** The same text in Spanish. */
  es: string;
}

// NFR-05: a map state is never shown by color alone; every state pairs a distinct icon with text.
export const MAP_STATES: readonly MapStateDefinition[] = [
  { state: "normal", icon: "●", text: "Online", es: "En línea" },
  { state: "parked", icon: "■", text: "Parked", es: "Estacionado" },
  { state: "stopped", icon: "Ⅱ", text: "Tracking stopped", es: "Rastreo detenido" },
  { state: "no-signal", icon: "○", text: "No signal", es: "Sin señal" },
  { state: "speeding", icon: "▲", text: "Speeding", es: "Exceso de velocidad" },
  { state: "engine-on", icon: "▶", text: "Engine on", es: "Motor encendido" },
  { state: "sos", icon: "!", text: "SOS", es: "SOS" },
] as const;

const STATE_BY_KEY = Object.fromEntries(
  MAP_STATES.map((entry) => [entry.state, entry]),
) as Record<MapState, MapStateDefinition>;

export interface VehicleMapStateProps {
  state: MapState;
  /** Optional custom text label. The standard state name remains in the accessible name. */
  label?: string;
  /** When false, renders an icon-only marker with an accessible aria-label. Defaults to true. */
  showLabel?: boolean;
  language?: Language;
}

export function VehicleMapState({ state, label, showLabel = true, language = "en" }: VehicleMapStateProps) {
  const { icon, text: english, es } = STATE_BY_KEY[state];
  const text = language === "es" ? es : english;
  const hasCustomLabel = Boolean(label && label !== text);
  const accessibleName = hasCustomLabel ? `${text}: ${label}` : text;

  return (
    <span
      className={`fp-map-state fp-map-state--${state}`}
      aria-label={showLabel ? undefined : accessibleName}
      role={showLabel ? undefined : "img"}
    >
      <span aria-hidden="true">{icon}</span>
      {showLabel ? (
        <>
          {hasCustomLabel ? <span className="fp-sr-only">{`${text}: `}</span> : null}
          {label ?? text}
        </>
      ) : null}
    </span>
  );
}
