import { useMutation } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { User } from "../../model/user";
import { resetUserPassword } from "../../services/userService";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { Dialog } from "../shared/Dialog";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { USER_TEXTS } from "./texts";

/** The temporary password of a user, once (Figma screen 15c). */
export function PasswordDialog({ password, onClose }: { password: string; onClose: () => void }) {
  const t = useTexts(USER_TEXTS);
  const { copy } = useTexts(SHARED_TEXTS);
  return (
    <Dialog
      title={t.password}
      onClose={onClose}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={() => void navigator.clipboard.writeText(password)}>
            {copy}
          </Button>
          <Button type="button" onClick={onClose}>
            {t.done}
          </Button>
        </>
      }
    >
      <code className="fp-password">{password}</code>
      <p>{t.passwordOnce}</p>
    </Dialog>
  );
}

export interface NewPasswordProps {
  accessToken: string;
  user: User;
  onClose: () => void;
}

/** It asks first: the password of now stops at once. */
export function NewPassword({ accessToken, user, onClose }: NewPasswordProps) {
  const t = useTexts(USER_TEXTS);
  const reset = useMutation({ mutationFn: () => resetUserPassword(accessToken, user.id ?? "") });
  if (reset.data) return <PasswordDialog key="password" password={reset.data.temporaryPassword} onClose={onClose} />;
  return (
    <ConfirmDialog
      title={t.newPassword}
      message={t.newPasswordText(user.name)}
      confirmLabel={t.createPassword}
      busy={reset.isPending}
      error={reset.isError ? t.notSaved : null}
      onConfirm={() => reset.mutate()}
      onCancel={onClose}
    />
  );
}
