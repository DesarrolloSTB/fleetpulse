import { Button, VehicleIcon } from "@fleetpulse/ui";
import type { User } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { initials } from "../shared/format";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { USER_TEXTS } from "./texts";

const ROLES: User["role"][] = ["DRIVER", "VEHICLE_OWNER", "ACCOUNT_ADMIN"];

export interface UserListProps {
  users: User[];
  vehicles: Vehicle[];
  onEdit: (user: User) => void;
}

// View: the users in one group for each role, so the role is not repeated in every row (FTW-281).
export function UserList({ users, vehicles, onEdit }: UserListProps) {
  const t = useTexts(USER_TEXTS);
  const { edit } = useTexts(SHARED_TEXTS);
  const vehicleText = ({ role, vehicleIds = [] }: User) => {
    if (role === "ACCOUNT_ADMIN") return <small>{t.allVehicles}</small>;
    return vehicleIds.length === 0 && <small>{t.noVehicle}</small>;
  };
  const groups = ROLES.map((role) => ({ title: t.groups[role], people: users.filter((user) => user.role === role) }));
  return (
    <div className="fp-users">
      {groups
        .filter(({ people }) => people.length > 0)
        .map(({ title, people }) => (
          <section key={title}>
            <h2>
              {title} <span>{people.length}</span>
            </h2>
            <ul className="fp-people" aria-label={title}>
              {people.map((user) => (
                <li key={user.id} className="fp-user">
                  <span className="fp-people__avatar" aria-hidden="true">
                    {initials(user.name)}
                  </span>
                  <span className="fp-people__name">
                    <strong>{user.name}</strong>
                    <small>{user.email}</small>
                  </span>
                  <span className="fp-user__vehicles">
                    {vehicleText(user)}
                    {user.role !== "ACCOUNT_ADMIN" &&
                      vehicles
                        .filter(({ id = "" }) => user.vehicleIds?.includes(id))
                        .map(({ id, plate, type }) => (
                          <span key={id} className="fp-user__plate">
                            <VehicleIcon type={type} />
                            {plate}
                          </span>
                        ))}
                  </span>
                  <Button type="button" variant="secondary" aria-label={t.editName(user.name)} onClick={() => onEdit(user)}>
                    {edit}
                  </Button>
                </li>
              ))}
            </ul>
          </section>
        ))}
    </div>
  );
}
