import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { User, UserInput } from "../../model/user";
import { ApiError } from "../../services/apiClient";
import { createUser, resetUserPassword, updateUser } from "../../services/userService";
import { SHELL_TEXTS } from "../../shell/texts";
import { Dialog } from "../shared/Dialog";
import { useLanguage } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { USER_TEXTS } from "./texts";

type Role = UserInput["role"];

export interface UserFormProps {
  accessToken: string;
  /** The user to edit; without it the form adds a new user. */
  user?: User;
  vehicles: { id: string; plate: string }[];
  onClose: () => void;
}

// View: window of Figma screens 15 (edit) and 15b (add). After a create or a password reset it shows the
// temporary password once (screen 15c). The engine stop is a future proposal, so canStopEngine is never sent.
export function UserForm({ accessToken, user, vehicles, onClose }: UserFormProps) {
  const [language] = useLanguage();
  const t = USER_TEXTS[language];
  const shared = SHARED_TEXTS[language];
  const { roles } = SHELL_TEXTS[language];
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
      <Dialog
        // Another window, not the form with new content: it must not ask about the text of the form.
        key="password"
        title={t.password}
        onClose={onClose}
        actions={
          <>
            <Button type="button" variant="secondary" onClick={() => void navigator.clipboard.writeText(password)}>
              {shared.copy}
            </Button>
            <Button type="button" onClick={onClose}>
              {t.done}
            </Button>
          </>
        }
      >
        <p>{t.passwordText}</p>
        <code className="fp-password">{password}</code>
        <p className="fp-panel__error">{t.passwordOnce}</p>
      </Dialog>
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
      // An admin can always share, so the form does not show the option (FTW-288).
      canShareLinks: role === "ACCOUNT_ADMIN" || form.has("canShareLinks"),
      canAddTrips: role === "DRIVER" && form.has("canAddTrips"),
      vehicleIds: role === "ACCOUNT_ADMIN" ? [] : form.getAll("vehicleIds").map(String).filter(Boolean),
    });
  }

  const title = user ? t.editUser : t.add;
  const error = save.error ?? reset.error;
  return (
    <Dialog
      title={title}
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
      <fieldset>
        <legend>{t.person}</legend>
        <label>
          {t.name}
          <input name="name" required maxLength={150} defaultValue={user?.name} />
        </label>
        <label>
          {t.email}
          <input name="email" type="email" required maxLength={255} defaultValue={user?.email} />
        </label>
        <label>
          {t.phone}
          <input name="phone" type="tel" maxLength={30} required={role === "DRIVER"} defaultValue={user?.phone ?? ""} />
        </label>
      </fieldset>
      <fieldset>
        <legend>{t.access}</legend>
        <label>
          {t.role}
          <select value={role} disabled={user !== undefined} onChange={(event) => setRole(event.target.value as Role)}>
            {user?.role === "ACCOUNT_ADMIN" && <option value="ACCOUNT_ADMIN">{roles.ACCOUNT_ADMIN}</option>}
            <option value="DRIVER">{roles.DRIVER}</option>
            <option value="VEHICLE_OWNER">{roles.VEHICLE_OWNER}</option>
          </select>
          {user && <small>{t.roleFixed}</small>}
        </label>
        {role !== "ACCOUNT_ADMIN" && (
          /* A driver has one vehicle, a vehicle owner can have several (US-03 #5). */
          <label key={role}>
            {role === "DRIVER" ? t.assigned : t.vehicles}
            <select
              name="vehicleIds"
              multiple={role === "VEHICLE_OWNER"}
              defaultValue={role === "DRIVER" ? (user?.vehicleIds?.[0] ?? "") : (user?.vehicleIds ?? [])}
            >
              {role === "DRIVER" && <option value="">{t.noVehicle}</option>}
              {vehicles.map(({ id, plate }) => (
                <option key={id} value={id}>
                  {plate}
                </option>
              ))}
            </select>
          </label>
        )}
        {role !== "ACCOUNT_ADMIN" && (
          <label className="fp-panel__check">
            <input type="checkbox" name="canShareLinks" defaultChecked={user?.canShareLinks ?? true} />
            {t.canShare}
          </label>
        )}
        {role === "DRIVER" && (
          <label className="fp-panel__check">
            <input type="checkbox" name="canAddTrips" defaultChecked={user?.canAddTrips} />
            {t.canAddTrips}
          </label>
        )}
      </fieldset>
      {user && (
        <Button type="button" variant="secondary" disabled={reset.isPending} onClick={() => reset.mutate()}>
          {t.resetPassword}
        </Button>
      )}
      {error && (
        <p className="fp-panel__error" role="alert">
          {(error instanceof ApiError && t.errors[error.code ?? ""]) || t.notSaved}
        </p>
      )}
    </Dialog>
  );
}
