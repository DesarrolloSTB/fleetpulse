import type { Alert } from "../../model/alert";
import type { Language } from "../shared/language";

const en = {
  types: {
    SOS: "Emergency SOS",
    POWER_CUT: "GPS without power",
    MOVED: "Moved while watched",
    ENGINE_ON: "Engine turned on",
    OFF_ROUTE: "Off route",
    OVER_SPEED: "Speed limit exceeded",
    LOW_BATTERY: "Low battery",
    NO_SIGNAL: "No signal",
  } satisfies Record<Alert["type"], string>,
  open: "Open",
  closed: "Closed",
  today: "Alerts of today",
  todayNew: (count: number) => `Alerts of today, ${count} new`,
  noneToday: "No alerts today",
  seeAll: "See all alerts",
};

export const ALERT_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    types: {
      SOS: "SOS de emergencia",
      POWER_CUT: "GPS sin energía",
      MOVED: "Se movió bajo vigilancia",
      ENGINE_ON: "Motor encendido",
      OFF_ROUTE: "Fuera de ruta",
      OVER_SPEED: "Límite de velocidad superado",
      LOW_BATTERY: "Batería baja",
      NO_SIGNAL: "Sin señal",
    },
    open: "Abierta",
    closed: "Cerrada",
    today: "Alertas de hoy",
    todayNew: (count) => `Alertas de hoy, ${count} ${count === 1 ? "nueva" : "nuevas"}`,
    noneToday: "Hoy no hay alertas",
    seeAll: "Ver todas las alertas",
  },
};
