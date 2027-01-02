import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import usersIcon from "../../assets/users.svg";
import type { User } from "../../model/user";
import { ApiError } from "../../services/apiClient";
import { deleteUser, fetchUsers } from "../../services/userService";
import { TopBar } from "../../shell/TopBar";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { useTexts } from "../shared/language";
import { EmptyState, ErrorState } from "../shared/ListStates";
import type { RowAction } from "../shared/RowMenu";
import { matches, NothingFound, SearchBox } from "../shared/SearchBox";
import { SHARED_TEXTS } from "../shared/texts";
import { useVehicleList } from "../vehicles/useVehicleList";
import { NewPassword } from "./NewPassword";
import { USER_TEXTS } from "./texts";
import { UserForm } from "./UserForm";
import { UserList } from "./UserList";

// Figma screen 15 (US-04): drivers and vehicle owners of the account, with the same states as Vehicles.
export function UsersPage({ accessToken, userId }: { accessToken: string; userId: string }) {
  const t = useTexts(USER_TEXTS);
  const { edit, remove: deleteText } = useTexts(SHARED_TEXTS);
  const queryClient = useQueryClient();
  const users = useQuery({ queryKey: ["users"], queryFn: () => fetchUsers(accessToken) });
  const vehicles = useVehicleList(accessToken).data;
  const [editing, setEditing] = useState<User | "new" | null>(null);
  const [deleting, setDeleting] = useState<User | null>(null);
  const [renewing, setRenewing] = useState<User | null>(null);
  const [query, setQuery] = useState("");
  const remove = useMutation({
    mutationFn: (id: string) => deleteUser(accessToken, id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["users"] });
      // The vehicles of this user have no driver or owner now.
      await queryClient.invalidateQueries({ queryKey: ["vehicles"] });
      setDeleting(null);
    },
  });

  let content;
  if (users.isPending) {
    content = <Loader label={t.loading} />;
  } else if (users.isError) {
    // A Personal account has no other users; FTW-182 will hide the menu entry for it.
    const personal = users.error instanceof ApiError && users.error.code === "PLAN_NOT_ALLOWED";
    content = (
      <ErrorState
        message={personal ? t.noOthers : t.notLoaded}
        onRetry={() => void users.refetch()}
      />
    );
  } else if (users.data.length === 0) {
    content = (
      <EmptyState
        icon={usersIcon}
        title={t.none}
        action={{ label: t.addFirst, onClick: () => setEditing("new") }}
      >
        {t.noneText}
      </EmptyState>
    );
  } else {
    const found = users.data.filter(({ name, email, vehicleIds }) =>
      matches(query, name, email, ...vehicles.filter(({ id = "" }) => vehicleIds?.includes(id)).map(({ plate }) => plate)),
    );
    const actions = (user: User): RowAction[] => [
      { label: edit, run: () => setEditing(user) },
      { label: t.newPassword, run: () => setRenewing(user) },
      // Nobody can delete the main admin or their own user.
      ...(user.isMainAdmin || user.id === userId ? [] : [{ label: deleteText, run: () => setDeleting(user), danger: true }]),
    ];
    content = (
      <>
        <div className="fp-list-tools">
          <SearchBox label={t.searchLabel} value={query} onChange={setQuery} />
        </div>
        {found.length > 0 ? <UserList users={found} vehicles={vehicles} actions={actions} /> : <NothingFound />}
      </>
    );
  }

  return (
    <>
      <TopBar title={t.title}>
        <Button type="button" onClick={() => setEditing("new")}>
          {t.add}
        </Button>
      </TopBar>
      <div className="fp-content">{content}</div>
      {editing && (
        <UserForm
          // A new key resets the form when another user is opened.
          key={editing === "new" ? "new" : editing.id}
          accessToken={accessToken}
          user={editing === "new" ? undefined : editing}
          users={users.data ?? []}
          vehicles={vehicles}
          onClose={() => setEditing(null)}
        />
      )}
      {renewing && <NewPassword accessToken={accessToken} user={renewing} onClose={() => setRenewing(null)} />}
      {deleting?.id && (
        <ConfirmDialog
          title={t.deleteUser}
          message={t.deleteText(deleting.name)}
          confirmLabel={deleteText}
          danger
          busy={remove.isPending}
          error={remove.error && (remove.error instanceof ApiError && remove.error.code === "USER_IN_USE" ? t.inUse : t.notDeleted)}
          onCancel={() => {
            remove.reset();
            setDeleting(null);
          }}
          onConfirm={() => remove.mutate(deleting.id!)}
        />
      )}
    </>
  );
}
