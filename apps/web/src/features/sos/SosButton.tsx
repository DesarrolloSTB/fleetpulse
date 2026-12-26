import { useState } from "react";
import alertIcon from "../../assets/alert.svg";
import { SosSheet, type SosVehicle } from "./SosSheet";

export interface SosButtonProps {
  accessToken: string;
  vehicle: SosVehicle;
  className: string;
}

/** One touch starts the count of an SOS (FTW-187). */
export function SosButton({ accessToken, vehicle, className }: SosButtonProps) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button type="button" className={className} onClick={() => setOpen(true)}>
        <span className="fp-icon" style={{ maskImage: `url("${alertIcon}")` }} aria-hidden="true" />
        SOS
      </button>
      {open && <SosSheet accessToken={accessToken} vehicle={vehicle} onClose={() => setOpen(false)} />}
    </>
  );
}
