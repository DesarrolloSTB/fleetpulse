import { VehicleIcon } from "@fleetpulse/ui";
import type { Vehicle } from "../../model/vehicle";
import { useTexts } from "../shared/language";
import { VEHICLE_DIALOG_TEXTS } from "./dialogTexts";
import "./vehicleTypeChoice.css";

const TYPES = ["CAR", "PICKUP", "TRUCK", "BUS", "MOTORCYCLE"] as const;

export interface VehicleTypeChoiceProps {
  value: Vehicle["type"];
  onChange: (type: Vehicle["type"]) => void;
}

/** The type of a vehicle, with its picture (FTW-368). */
export function VehicleTypeChoice({ value, onChange }: VehicleTypeChoiceProps) {
  const t = useTexts(VEHICLE_DIALOG_TEXTS);
  return (
    <div className="fp-types" role="radiogroup" aria-label={t.type}>
      {TYPES.map((type) => (
        <label key={type}>
          <input type="radio" name="vehicleType" value={type} className="fp-sr-only" checked={type === value} onChange={() => onChange(type)} />
          <VehicleIcon type={type} />
          {t.types[type]}
        </label>
      ))}
    </div>
  );
}
