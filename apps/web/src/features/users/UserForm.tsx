import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button, GlassPicker } from "@fleetpulse/ui";
import userIcon from "../../assets/user.svg";
import type { User, UserInput } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { createUser, updateUser } from "../../services/userService";
import { SHELL_TEXTS } from "../../shell/texts";
import { Dialog } from "../shared/Dialog";
import { FormGroup, FormRow } from "../shared/FormRows";
import { initials } from "../shared/format";
import { useLanguage } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { PasswordDialog } from "./NewPassword";
import { PermissionFields } from "./PermissionFields";
import { permissionsOf } from "./permissions";
import { USER_TEXTS } from "./texts";
import { VehicleChoice } from "./VehicleChoice";

type Role = UserInput["role"];

export interface UserFormProps {
  accessToken: string;
  /** The user to edit; without it the form adds a new user. */
  user?: User;
  users: User[];
  vehicles: Vehicle[];
  onClose: () => void;
}

// View: panel to add or edit a user (Figma screens 15 and 15b, FTW-368). A new user gets a temporary password.
// The engine stop is a future proposal, so canStopEngine is never sent.
export function UserForm({ accessToken, user, users, vehicles, onClose }: UserFormProps) {
  const [language] = useLanguage();
  const t = USER_TEXTS[language];
  const shared = SHARED_TEXTS[language];
  const { roles } = SHELL_TEXTS[language];
  const queryClient = useQueryClient();
  const [role, setRole] = useState<Role>(user?.role ?? "DRIVER");
  const save = useMutation({
    mutationFn: (input: UserInput) => (user?.id ? updateUser(accessToken, user.id, input) : createUser(accessToken, input)),
    onSuccess: async (saved) => {
      // Saving can move a vehicle to this user, so the vehicle list must refresh too (FTW-177 audit).
      await Promise.all(["users", "vehicles"].map((key) => queryClient.invalidateQueries({ queryKey: [key] })));
      if (!saved.temporaryPassword) onClose();
    },
  });

  // Another window, not the form with new content: it must not ask about the text of the form.
  if (save.data?.temporaryPassword) return <PasswordDialog key="password" password={save.data.temporaryPassword} onClose={onClose} />;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const value = (name: string) => String(form.get(name) ?? "").trim();
    save.mutate({
      name: value("name"),
      email: value("email"),
      role,
      phone: value("phone") || null,
      ...permissionsOf(form, role),
      // A vehicle that is not in the list yet stays with the user.
      vehicleIds: [...form.getAll("vehicleIds").map(String).filter(Boolean), ...(user?.vehicleIds ?? []).filter((id) => !vehicles.some((vehicle) => vehicle.id === id))],
    });
  }

  return (
    <Dialog
      title={user ? t.editUser : t.add}
      side={{
        picture: user ? initials(user.name) : <span className="fp-icon" style={{ maskImage: `url("${userIcon}")` }} />,
        subtitle: user && roles[role],
      }}
      onClose={onClose}
      onSubmit={submit}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {shared.cancel}
          </Button>
          <Button type="submit" disabled={save.isPending}>
            {user ? shared.save : t.create}
          </Button>
        </>
      }
    >
      {!user && (
        <GlassPicker
          label={t.role}
          options={[
            { value: "DRIVER", label: roles.DRIVER },
            { value: "VEHICLE_OWNER", label: roles.VEHICLE_OWNER },
          ]}
          value={role}
          onChange={setRole}
        />
      )}
      <FormGroup title={t.person}>
        <FormRow label={t.name}>
          <input name="name" required maxLength={150} defaultValue={user?.name} />
        </FormRow>
        <FormRow label={t.email}>
          <input name="email" type="email" required maxLength={255} defaultValue={user?.email} />
        </FormRow>
        <FormRow label={t.phone}>
          <input name="phone" type="tel" maxLength={30} required={role === "DRIVER"} placeholder={role === "DRIVER" ? "" : shared.optional} defaultValue={user?.phone ?? ""} />
        </FormRow>
      </FormGroup>
      {role !== "ACCOUNT_ADMIN" && <VehicleChoice key={role} role={role} user={user} users={users} vehicles={vehicles} />}
      <PermissionFields role={role} user={user} />
      {save.error && (
        <p className="fp-panel__error" role="alert">
          {(save.error instanceof ApiError && t.errors[save.error.code ?? ""]) || t.notSaved}
        </p>
      )}
    </Dialog>
  );
}
