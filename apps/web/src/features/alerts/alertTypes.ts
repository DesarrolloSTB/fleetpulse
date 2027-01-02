import alertIcon from "../../assets/alert.svg";
import batteryIcon from "../../assets/battery.svg";
import gaugeIcon from "../../assets/gauge.svg";
import pinIcon from "../../assets/pin.svg";
import plugIcon from "../../assets/plug.svg";
import powerIcon from "../../assets/power.svg";
import routeIcon from "../../assets/route.svg";
import signalIcon from "../../assets/no-signal.svg";
import truckIcon from "../../assets/truck.svg";
import type { Alert } from "../../model/alert";

/** Importance and icon of each alert. Its name is in texts.ts, so the color is never the only sign. */
export const ALERT_TYPES: Record<Alert["type"], { level: "critical" | "warning" | "notice"; icon: string }> = {
  SOS: { level: "critical", icon: alertIcon },
  POWER_CUT: { level: "critical", icon: plugIcon },
  MOVED: { level: "critical", icon: truckIcon },
  ENGINE_ON: { level: "critical", icon: powerIcon },
  OFF_ROUTE: { level: "warning", icon: routeIcon },
  OVER_SPEED: { level: "warning", icon: gaugeIcon },
  LOW_BATTERY: { level: "notice", icon: batteryIcon },
  NO_SIGNAL: { level: "notice", icon: signalIcon },
  ZONE_ENTERED: { level: "notice", icon: pinIcon },
  ZONE_LEFT: { level: "notice", icon: pinIcon },
};
