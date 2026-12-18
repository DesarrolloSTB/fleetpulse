import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import usersIcon from "../../assets/users.svg";
import type { User } from "../../model/user";
import { ApiError } from "../../services/apiClient";
import { fetchUsers } from "../../services/userService";
import { TopBar } from "../../shell/AppShell";
import { useVehicleList } from "../vehicles/useVehicleList";
import { UserForm } from "./UserForm";

const ROLES: Record<User["role"], string> = {
  ACCOUNT_ADMIN: "Account admin",
  DRIVER: "Driver",
  VEHICLE_OWNER: "Vehicle owner",
};

// Figma screen 15 (US-04): drivers and vehicle owners of the account, with the same states as Vehicles.
export function UsersPage({ accessToken }: { accessToken: string }) {
  const users = useQuery({ queryKey: ["users"], queryFn: () => fetchUsers(accessToken) });
  const vehicles = useVehicleList(accessToken).data;
  const [editing, setEditing] = useState<User | "new" | null>(null);
  const plates = (ids: string[] = []) =>
    ids.map((id) => vehicles.find((vehicle) => vehicle.id === id)?.plate).filter(Boolean).join(", ");

  let content;
  if (users.isPending) {
    content = (
      <div className="fp-skeleton" aria-busy="true">
        <p className="fp-sr-only" role="status">
          Loading users…
        </p>
        {[0, 1, 2].map((index) => (
          <span key={index} className="fp-skeleton__row" />
        ))}
      </div>
    );
  } else if (users.isError) {
    // A Personal account has no other users; FTW-182 will hide the menu entry for it.
    const personal = users.error instanceof ApiError && users.error.code === "PLAN_NOT_ALLOWED";
    content = (
      <div className="fp-state" role="alert">
        <p>{personal ? "Your plan has no other users." : "Could not load the users."}</p>
        <Button type="button" onClick={() => void users.refetch()}>
          Retry
        </Button>
      </div>
    );
  } else if (users.data.length === 0) {
    content = (
      <div className="fp-state">
        <span className="fp-state__icon" aria-hidden="true">
          <span className="fp-icon" style={{ maskImage: `url("${usersIcon}")` }} />
        </span>
        <p className="fp-state__title" role="status">
          No users yet.
        </p>
        <p>Add your drivers and vehicle owners. Each one gets a temporary password.</p>
      </div>
    );
  } else {
    content = (
      <table className="fp-table">
        <caption className="fp-sr-only">Users</caption>
        <thead>
          <tr>
            {["Name", "Email", "Role", "Vehicles"].map((column) => (
              <th key={column} scope="col">
                {column}
              </th>
            ))}
            <th scope="col">
              <span className="fp-sr-only">Actions</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {users.data.map((user) => (
            <tr key={user.id}>
              <td data-label="Name">{user.name}</td>
              <td data-label="Email">{user.email}</td>
              <td data-label="Role">{ROLES[user.role]}</td>
              <td data-label="Vehicles">{plates(user.vehicleIds)}</td>
              <td>
                <Button type="button" variant="secondary" onClick={() => setEditing(user)}>
                  Edit
                </Button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    );
  }

  return (
    <>
      <TopBar title="Users">
        <Button type="button" onClick={() => setEditing("new")}>
          Add user
        </Button>
      </TopBar>
      <div className="fp-content">{content}</div>
      {editing && (
        <UserForm
          // A new key resets the form when another user is opened.
          key={editing === "new" ? "new" : editing.id}
          accessToken={accessToken}
          user={editing === "new" ? undefined : editing}
          // A vehicle has one driver: the admin sees who drives it now before giving it to another one (FTW-193).
          vehicles={vehicles.map(({ id = "", plate, driverId }) => {
            const driver = users.data?.find((other) => other.id === driverId)?.name;
            return { id, plate: driver ? `${plate} (${driver})` : plate };
          })}
          onClose={() => setEditing(null)}
        />
      )}
    </>
  );
}
