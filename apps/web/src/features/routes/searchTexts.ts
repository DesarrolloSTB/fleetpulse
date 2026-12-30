import type { Language } from "../shared/language";
import type { RouteOrder } from "./routeSearch";

const en = {
  from: "From",
  to: "To",
  anyCity: "Any city",
  swap: "Change the direction",
  found: (count: number) => (count === 1 ? "1 route" : `${count} routes`),
  order: "Order",
  orders: { used: "Most used", recent: "Most recent", name: "By name" } satisfies Record<RouteOrder, string>,
  trips: (count: number) => (count === 1 ? "1 trip" : `${count} trips`),
  notUsed: "Not used yet",
  wayBack: "For the way back",
  singles: (count: number) => `Only for one trip (${count})`,
  singlesText: "They were drawn for one trip. Save the ones that you will use again.",
  notKept: "Could not save the route. Try again.",
  seeAll: (count: number) => `See the ${count} routes`,
};

export const SEARCH_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    from: "Desde",
    to: "Hasta",
    anyCity: "Cualquier ciudad",
    swap: "Cambiar el sentido",
    found: (count) => (count === 1 ? "1 ruta" : `${count} rutas`),
    order: "Orden",
    orders: { used: "Más usadas", recent: "Más recientes", name: "Por nombre" },
    trips: (count) => (count === 1 ? "1 viaje" : `${count} viajes`),
    notUsed: "Sin usar",
    wayBack: "Sirve de regreso",
    singles: (count) => `Solo de un viaje (${count})`,
    singlesText: "Se dibujaron para un viaje. Guarda las que vas a usar otra vez.",
    notKept: "No se pudo guardar la ruta. Intenta de nuevo.",
    seeAll: (count) => `Ver las ${count} rutas`,
  },
};
