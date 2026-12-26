import batteryIcon from "../../assets/battery.svg";
import pinIcon from "../../assets/pin.svg";
import powerIcon from "../../assets/power.svg";
import signalIcon from "../../assets/signal.svg";
import type { Signal } from "../../model/vehicle";
import { timeAgo } from "../shared/format";
import { useMinute } from "../shared/useMinute";
import { engineText, movementText, reportsNow, signalText, type VehicleRow } from "../vehicles/vehicleRow";
import { duration } from "./lastWeek";
import "./nowTab.css";

type Tone = "good" | "warning" | "danger" | "none";

const LOW_BATTERY = 15;
const SIGNAL_TONES: Record<Signal, Tone> = { GOOD: "good", WEAK: "warning", NONE: "danger" };

function batteryTone(battery: string): Tone {
  if (battery === "No power") return "danger";
  const percent = Number.parseInt(battery);
  if (Number.isNaN(percent)) return "none";
  return percent <= LOW_BATTERY ? "warning" : "good";
}

const signalTone = (signal?: Signal) => (signal ? SIGNAL_TONES[signal] : "none");

/** How old the data is, and for how long the vehicle moves or is stopped (FTW-314). */
function when(row: VehicleRow): string {
  if (row.stoppedAt) return `Tracking stopped ${row.stoppedAt}`;
  if (!reportsNow(row) || !row.recordedAt) return `Last position ${row.lastPosition}`;
  const age = timeAgo(row.recordedAt);
  if (!row.movement?.since) return age;
  // The clock of this device can be behind the server.
  const minutes = Math.max(0, (Date.now() - Date.parse(row.movement.since)) / 60_000);
  return `${age} · ${movementText(row)} for ${duration(minutes)}`;
}

/** What the vehicle does at this moment (FTW-312). A phone reports no engine and no mobile signal, so it has two cards. */
export function NowTab({ row }: { row: VehicleRow }) {
  useMinute();
  const cards: { label: string; icon: string; text: string; tone: Tone }[] = [
    { label: "Battery", icon: batteryIcon, text: row.battery, tone: batteryTone(row.battery) },
    { label: "GPS", icon: pinIcon, text: signalText(row.gpsSignal), tone: signalTone(row.gpsSignal) },
  ];
  if (row.deviceType !== "PHONE") {
    cards.unshift({ label: "Engine", icon: powerIcon, text: row.ignition === null ? "—" : engineText(row.ignition), tone: row.ignition ? "good" : "none" });
    cards.push({ label: "Mobile", icon: signalIcon, text: signalText(row.mobileSignal), tone: signalTone(row.mobileSignal) });
  }

  return (
    <>
      <div className={`fp-now${reportsNow(row) ? "" : " fp-now--old"}`}>
        <strong>{row.kmh === undefined ? "—" : Math.round(row.kmh)}</strong>
        <p>
          km/h
          <small>{when(row)}</small>
          {row.driver && <small>{row.driver}</small>}
        </p>
      </div>
      <dl className="fp-vehicle-panel__tiles">
        {cards.map(({ label, icon, text, tone }) => (
          <div key={label} className={`fp-now__card fp-now__card--${reportsNow(row) ? tone : "none"}`}>
            <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} aria-hidden="true" />
            <dt>{label}</dt>
            <dd>{text}</dd>
          </div>
        ))}
      </dl>
    </>
  );
}
