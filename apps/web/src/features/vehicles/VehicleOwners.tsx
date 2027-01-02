import { useState } from "react";
import type { User } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { FormGroup } from "../shared/FormRows";
import { useTexts } from "../shared/language";
import { MANY, matches, SearchBox } from "../shared/SearchBox";
import { VEHICLE_DIALOG_TEXTS } from "./dialogTexts";
import "../shared/choiceRow.css";

/** One or more owners: all of them see the vehicle, its trips and its alerts (FTW-369). */
export function VehicleOwners({ vehicle, users }: { vehicle?: Vehicle; users: User[] }) {
  const t = useTexts(VEHICLE_DIALOG_TEXTS);
  const [query, setQuery] = useState("");
  const isOwner = ({ id = "" }: User) => vehicle?.ownerIds?.includes(id) ?? false;
  // The owners of now go first.
  const people = users.filter((user) => user.role === "VEHICLE_OWNER").sort((a, b) => Number(isOwner(b)) - Number(isOwner(a)));
  if (people.length === 0) return null;
  return (
    <FormGroup title={t.owners}>
      {people.length > MANY && (
        <div className="fp-group__pick">
          <SearchBox label={t.searchOwner} value={query} onChange={setQuery} />
        </div>
      )}
      {people.map((user) => (
        // Hidden and not removed: it keeps its answer.
        <label key={user.id} className="fp-field fp-choice" hidden={!matches(query, user.name)}>
          <span>{user.name}</span>
          <input type="checkbox" name="ownerIds" value={user.id} defaultChecked={isOwner(user)} />
        </label>
      ))}
    </FormGroup>
  );
}
