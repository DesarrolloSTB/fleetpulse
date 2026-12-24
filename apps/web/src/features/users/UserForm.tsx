import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button, liquidGlass } from "@fleetpulse/ui";
import type { User, UserInput } from "../../model/user";
import { ApiError } from "../../services/apiClient";
import { createUser, resetUserPassword, updateUser } from "../../services/userService";

type Role = UserInput["role"];

export interface UserFormProps {
  accessToken: string;
  /** The user to edit; without it the form adds a new user. */
  user?: User;
  vehicles: { id: string; plate: string }[];
  onClose: () => void;
}

function errorMessage(error: unknown): string {
  switch (error instanceof ApiError ? error.code : undefined) {
    case "EMAIL_TAKEN":
      return "This email is already used.";
    case "PHONE_REQUIRED":
      return "Phone is required for a driver.";
    case "ONE_VEHICLE_PER_DRIVER":
      return "A driver can have only one vehicle at a time.";
    case "MAIN_ADMIN_PROTECTED":
      return "Only the main admin can modify this user.";
    case "UNKNOWN_VEHICLE":
      return "A vehicle is not in this account.";
    default:
      return "Could not save the user. Try again.";
  }
}

// View: side panel of Figma screens 15 (edit) and 15b (add). After a create or a password reset it
// shows the temporary password once (screen 15c). "Can share links" comes with FTW-179, and the
// engine stop is a future proposal, so canStopEngine is never sent.
export function UserForm({ accessToken, user, vehicles, onClose }: UserFormProps) {
  const queryClient = useQueryClient();
  const [role, setRole] = useState<Role>(user?.role ?? "DRIVER");
  const [password, setPassword] = useState<string | null>(null);
  const save = useMutation({
    mutationFn: (input: UserInput) =>
      user?.id ? updateUser(accessToken, user.id, input) : createUser(accessToken, input),
    onSuccess: async (saved) => {
      await queryClient.invalidateQueries({ queryKey: ["users"] });
      // Saving can move a vehicle to this user, so the vehicle list must refresh too (FTW-177 audit).
      await queryClient.invalidateQueries({ queryKey: ["vehicles"] });
      if (saved.temporaryPassword) setPassword(saved.temporaryPassword);
      else onClose();
    },
  });
  const reset = useMutation({
    mutationFn: () => resetUserPassword(accessToken, user?.id ?? ""),
    onSuccess: (result) => setPassword(result.temporaryPassword),
  });

  if (password !== null) {
    return (
      <section className="fp-panel fp-glass" ref={liquidGlass} aria-label="Temporary password">
        <h2 className="fp-panel__title">Temporary password</h2>
        <p>Give it to the user. Keycloak asks for a new password at the first login.</p>
        <code className="fp-password">{password}</code>
        <p className="fp-panel__error">This password is shown only once.</p>
        <div className="fp-panel__actions">
          <Button type="button" variant="secondary" onClick={() => void navigator.clipboard.writeText(password)}>
            Copy
          </Button>
          <Button type="button" onClick={onClose}>
            Done
          </Button>
        </div>
      </section>
    );
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const phone = String(form.get("phone") ?? "").trim();
    save.mutate({
      name: String(form.get("name")).trim(),
      email: String(form.get("email")).trim(),
      role,
      phone: phone || null,
      canShareLinks: user?.canShareLinks ?? false,
      vehicleIds: role === "ACCOUNT_ADMIN" ? [] : form.getAll("vehicleIds").map(String).filter(Boolean),
    });
  }

  const title = user ? "Edit user" : "Add user";
  const error = save.error ?? reset.error;
  return (
    <form className="fp-panel fp-glass" ref={liquidGlass} aria-label={title} onSubmit={submit}>
      <h2 className="fp-panel__title">{title}</h2>
      <label>
        Full name
        <input name="name" required maxLength={150} defaultValue={user?.name} />
      </label>
      <label>
        Email
        <input name="email" type="email" required maxLength={255} defaultValue={user?.email} />
      </label>
      <label>
        Phone
        <input name="phone" type="tel" maxLength={30} required={role === "DRIVER"} defaultValue={user?.phone ?? ""} />
      </label>
      <label>
        Role
        <select value={role} disabled={user !== undefined} onChange={(event) => setRole(event.target.value as Role)}>
          {user?.role === "ACCOUNT_ADMIN" && <option value="ACCOUNT_ADMIN">Account admin</option>}
          <option value="DRIVER">Driver</option>
          <option value="VEHICLE_OWNER">Vehicle owner</option>
        </select>
        {user && <small>The role cannot change after the user is created.</small>}
      </label>
      {role !== "ACCOUNT_ADMIN" && (
        /* A driver has one vehicle, a vehicle owner can have several (US-03 #5). */
        <label key={role}>
          {role === "DRIVER" ? "Assigned vehicle" : "Vehicles"}
          <select
            name="vehicleIds"
            multiple={role === "VEHICLE_OWNER"}
            defaultValue={role === "DRIVER" ? (user?.vehicleIds?.[0] ?? "") : (user?.vehicleIds ?? [])}
          >
            {role === "DRIVER" && <option value="">No vehicle</option>}
            {vehicles.map(({ id, plate }) => (
              <option key={id} value={id}>
                {plate}
              </option>
            ))}
          </select>
        </label>
      )}
      {user && (
        <Button type="button" variant="secondary" disabled={reset.isPending} onClick={() => reset.mutate()}>
          Reset password
        </Button>
      )}
      {error && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(error)}
        </p>
      )}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" onClick={onClose}>
          Cancel
        </Button>
        <Button type="submit" disabled={save.isPending}>
          {user ? "Save" : "Create user"}
        </Button>
      </div>
    </form>
  );
}
