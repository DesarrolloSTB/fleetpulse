import type { Alert } from "../../model/alert";
import type { Language } from "../shared/language";

/** The server writes these texts in English (AlertPolicy.java and JdbcSosAdapter.java). */
const SPANISH: [RegExp, string][] = [
  [/^No signal for (\d+) minutes$/, "Sin señal por $1 minutos"],
  [/^(\d+) m from the route$/, "A $1 m de la ruta"],
  [/^Battery at (\d+)%$/, "Batería al $1%"],
  [/^It works with its own battery$/, "Funciona con su propia batería"],
  [/^Engine on while watched$/, "Se encendió bajo vigilancia"],
  [/^Moved with the engine off$/, "Con el motor apagado"],
  [/^Panic button of the vehicle$/, "Botón de pánico del vehículo"],
];

/** The detail of an alert in the language of the user. A speed or a new text stays as it came. */
export function alertValue(value: Alert["value"], language: Language) {
  if (!value || language === "en") return value;
  return SPANISH.reduce((text, [english, spanish]) => text.replace(english, spanish), value);
}
