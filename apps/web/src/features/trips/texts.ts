import type { Language } from "../shared/language";

const en = {
  trip: "Trip",
  withoutCustomer: "Without customer",
  next: "Next",
  progress: "Part of the way",
  ofKm: (part: string, km: string) => `${part} of ${km} km`,
  kmLeft: (km: string) => `${km} km left`,
  loadingLink: "Loading link…",
  linkNotLoaded: "Could not load the trip link.",
  theTrip: "the trip",
  tripLink: "Trip link",
};

export const TRIP_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    trip: "Viaje",
    withoutCustomer: "Sin cliente",
    next: "Siguiente",
    progress: "Parte del camino",
    ofKm: (part, km) => `${part} de ${km} km`,
    kmLeft: (km) => `Faltan ${km} km`,
    loadingLink: "Cargando el enlace…",
    linkNotLoaded: "No se pudo cargar el enlace del viaje.",
    theTrip: "el viaje",
    tripLink: "Enlace del viaje",
  },
};
