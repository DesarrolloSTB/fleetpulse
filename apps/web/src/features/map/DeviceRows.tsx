import smartphoneIcon from "../../assets/smartphone.svg";
import truckIcon from "../../assets/truck.svg";
import type { VehicleDevices } from "../../model/vehicle";
import { timeAgo } from "../shared/format";
import { useLanguage } from "../shared/language";
import { MAP_TEXTS } from "./texts";
import "./deviceRows.css";

/** Which devices of the vehicle are on, and which one gives the location (FTW-353). */
export function DeviceRows({ devices: { gps, phone, phoneWithVehicle, phoneGivesLocation } }: { devices: VehicleDevices }) {
  const [language] = useLanguage();
  const t = MAP_TEXTS[language].devices;
  const phoneNote = !phoneWithVehicle ? t.away : phoneGivesLocation ? t.givesLocation : t.withVehicle;
  const rows = [
    { name: t.gps, icon: truckIcon, report: gps, none: t.neverReported, note: phoneGivesLocation ? undefined : t.givesLocation },
    { name: t.phone, icon: smartphoneIcon, report: phone, none: t.off, note: phoneNote },
  ];
  return (
    <ul className="fp-devices" aria-label={t.title}>
      {rows.map(({ name, icon, report, none, note }) => (
        <li key={name}>
          <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
          <b>{name}</b>
          <span className={`fp-devices__state${report ? (report.on ? " fp-devices__state--on" : " fp-devices__state--silent") : ""}`}>
            {!report ? none : report.on ? t.on : t.lastSignal(timeAgo(report.lastAt, language))}
          </span>
          {report?.on && note && <small>{note}</small>}
        </li>
      ))}
    </ul>
  );
}
