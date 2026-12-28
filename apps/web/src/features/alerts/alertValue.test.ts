import { expect, it } from "vitest";
import { alertValue } from "./alertValue";

it.each([
  ["No signal for 5 minutes", "Sin señal por 5 minutos"],
  ["820 m from the route", "A 820 m de la ruta"],
  ["Battery at 12%", "Batería al 12%"],
  ["It works with its own battery", "Funciona con su propia batería"],
  ["Engine on while watched", "Se encendió bajo vigilancia"],
  ["Moved with the engine off", "Con el motor apagado"],
  ["Panic button of the vehicle", "Botón de pánico del vehículo"],
])("says %s in Spanish, and leaves it in English", (english, spanish) => {
  expect(alertValue(english, "es")).toBe(spanish);
  expect(alertValue(english, "en")).toBe(english);
});

it("does not touch a speed, a text that it does not know or an alert without detail", () => {
  expect(alertValue("82 km/h", "es")).toBe("82 km/h");
  expect(alertValue("Something new", "es")).toBe("Something new");
  expect(alertValue(null, "es")).toBeNull();
});
