import pinIcon from "../../assets/pin.svg";
import type { PlaceAddress } from "../../services/addressService";
import { addressLines } from "../shared/format";
import { useLanguage } from "../shared/language";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { useVehicleAddress } from "./useVehicleAddress";
import "./vehicleAddress.css";

/** The street, and under it the area, the city and the province. */
export function AddressBlock({ address }: { address: PlaceAddress }) {
  const [language] = useLanguage();
  const [street, zone] = addressLines(address, language);
  return (
    <span className="fp-address">
      <span className="fp-icon" style={{ maskImage: `url("${pinIcon}")` }} aria-hidden="true" />
      <span>
        <b>{street}</b>
        {zone && <small>{zone}</small>}
      </span>
    </span>
  );
}

/** View: where the open vehicle is now (FTW-366). */
export function VehicleAddress({ accessToken, row }: { accessToken: string; row: VehicleRow }) {
  const address = useVehicleAddress(accessToken, row);
  return address && <AddressBlock address={address} />;
}
