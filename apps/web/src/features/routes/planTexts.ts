import type { Language } from "../shared/language";

const en = {
  map: "Route map",
  tapStart: "Tap the start on the map",
  tapNewStart: "Tap the new start on the map",
  tapDestination: "Now tap the destination",
  tapNewDestination: "Tap the new destination on the map",
  calculating: "Calculating the route…",
  noRoute: "There is no route between these places.",
  notCalculated: "Could not calculate the route. Move a mark to try again.",
  name: "Name of the route",
  lookingAddress: "Looking for the address…",
  noAddress: "Without an address. Write a name.",
  near: (place: string) => `Near ${place}`,
  search: "Search or tap the map",
  writeName: "Write a name",
  callIt: (name: string) => `Call this place “${name}”`,
  remove: (end: string) => `Remove: ${end}`,
  looking: "Looking for places…",
  notFound: "No place with that name. Tap the map.",
  notSearched: "Could not search. Tap the map.",
};

/** The texts of the big map where a route is made (FTW-342). */
export const PLAN_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    map: "Mapa de la ruta",
    tapStart: "Toca la salida en el mapa",
    tapNewStart: "Toca la nueva salida en el mapa",
    tapDestination: "Ahora toca el destino",
    tapNewDestination: "Toca el nuevo destino en el mapa",
    calculating: "Calculando la ruta…",
    noRoute: "No hay una ruta entre estos lugares.",
    notCalculated: "No se pudo calcular la ruta. Mueve una marca para intentar de nuevo.",
    name: "Nombre de la ruta",
    lookingAddress: "Buscando la dirección…",
    noAddress: "Sin dirección. Escribe un nombre.",
    near: (place) => `Cerca de ${place}`,
    search: "Busca o toca el mapa",
    writeName: "Escribe un nombre",
    callIt: (name) => `Llamar a este lugar “${name}”`,
    remove: (end) => `Quitar: ${end}`,
    looking: "Buscando lugares…",
    notFound: "No hay un lugar con ese nombre. Toca el mapa.",
    notSearched: "No se pudo buscar. Toca el mapa.",
  },
};
