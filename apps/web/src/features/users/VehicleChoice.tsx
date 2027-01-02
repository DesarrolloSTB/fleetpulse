import { useState } from "react";
import { VehicleIcon } from "@fleetpulse/ui";
import type { Role, User } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { FormGroup } from "../shared/FormRows";
import { useTexts } from "../shared/language";
import { MANY, matches, SearchBox } from "../shared/SearchBox";
import { USER_TEXTS } from "./texts";
import "../shared/choiceRow.css";

export interface VehicleChoiceProps {
  role: Role;
  user?: User;
  users: User[];
  vehicles: Vehicle[];
}

/** The vehicles of a user: one for a driver, and several for an owner (US-03 #5). Each one says who has it now. */
export function VehicleChoice({ role, user, users, vehicles }: VehicleChoiceProps) {
  const t = useTexts(USER_TEXTS);
  const [query, setQuery] = useState("");
  const isDriver = role === "DRIVER";
  const input = (id: string) => (
    <input type={isDriver ? "radio" : "checkbox"} name="vehicleIds" value={id} defaultChecked={id ? user?.vehicleIds?.includes(id) : !user?.vehicleIds?.length} />
  );
  return (
    <FormGroup title={isDriver ? t.assigned : t.vehicles}>
      {vehicles.length > MANY && (
        <div className="fp-group__pick">
          <SearchBox label={t.searchVehicle} value={query} onChange={setQuery} />
        </div>
      )}
      {isDriver && (
        <label className="fp-field fp-choice">
          <span>{t.noVehicle}</span>
          {input("")}
        </label>
      )}
      {vehicles.map(({ id = "", plate, model, type, driverId, ownerIds = [] }) => {
        const holders = isDriver ? [driverId] : ownerIds;
        const others = users.filter((person) => person.id !== user?.id && holders.includes(person.id)).map(({ name }) => name).join(", ");
        return (
          // Hidden and not removed: it keeps its answer.
          <label key={id} className="fp-field fp-choice" hidden={!matches(query, plate, model)}>
            <VehicleIcon type={type} />
            <span>
              <strong>{plate}</strong>
              <small>{others ? `${model} · ${isDriver ? t.nowOf(others) : t.alsoOf(others)}` : model}</small>
            </span>
            {input(id)}
          </label>
        );
      })}
    </FormGroup>
  );
}
