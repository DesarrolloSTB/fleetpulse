import alertIcon from "../../assets/alert.svg";
import batteryIcon from "../../assets/battery.svg";
import gaugeIcon from "../../assets/gauge.svg";
import plugIcon from "../../assets/plug.svg";
import powerIcon from "../../assets/power.svg";
import routeIcon from "../../assets/route.svg";
import signalIcon from "../../assets/no-signal.svg";
import truckIcon from "../../assets/truck.svg";
import type { Alert } from "../../model/alert";

/** Name, importance and icon of each alert, so the color is never the only sign. */
export const ALERT_TYPES: Record<Alert["type"], { label: string; level: "critical" | "warning" | "notice"; icon: string }> = {
  SOS: { label: "Emergency SOS", level: "critical", icon: alertIcon },
  POWER_CUT: { label: "GPS without power", level: "critical", icon: plugIcon },
  MOVED: { label: "Moved while watched", level: "critical", icon: truckIcon },
  ENGINE_ON: { label: "Engine turned on", level: "critical", icon: powerIcon },
  OFF_ROUTE: { label: "Off route", level: "warning", icon: routeIcon },
  OVER_SPEED: { label: "Speed limit exceeded", level: "warning", icon: gaugeIcon },
  LOW_BATTERY: { label: "Low battery", level: "notice", icon: batteryIcon },
  NO_SIGNAL: { label: "No signal", level: "notice", icon: signalIcon },
};
