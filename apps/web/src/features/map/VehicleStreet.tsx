import { useEffect, useRef, useState } from "react";
import pinIcon from "../../assets/pin.svg";
import { shortAddress } from "../shared/format";
import { useLanguage } from "../shared/language";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LISTED_VEHICLE, useVehicleAddress } from "./useVehicleAddress";
import "./vehicleAddress.css";

/** View: the street and the city of a vehicle of the list, or its model without them. Only a card on the screen asks (FTW-366). */
export function VehicleStreet({ accessToken, row }: { accessToken: string; row: VehicleRow }) {
  const [language] = useLanguage();
  const line = useRef<HTMLSpanElement>(null);
  const [seen, setSeen] = useState(false);
  useEffect(() => {
    const watcher = new IntersectionObserver(([entry]) => setSeen(entry!.isIntersecting));
    watcher.observe(line.current!);
    return () => watcher.disconnect();
  }, []);
  const address = useVehicleAddress(accessToken, row, LISTED_VEHICLE, seen);
  const text = address ? shortAddress(address, language) : row.model;
  return (
    <span className="fp-street" ref={line} title={text}>
      {address && <span className="fp-icon" style={{ maskImage: `url("${pinIcon}")` }} aria-hidden="true" />}
      <span>{text}</span>
    </span>
  );
}
