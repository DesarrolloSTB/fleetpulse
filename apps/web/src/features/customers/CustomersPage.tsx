import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import buildingIcon from "../../assets/building.svg";
import type { Customer } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { deleteCustomer, fetchCustomers } from "../../services/customerService";
import { TopBar } from "../../shell/TopBar";
import { SHELL_TEXTS } from "../../shell/texts";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { useTexts } from "../shared/language";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { matches, NothingFound, SearchBox } from "../shared/SearchBox";
import { SHARED_TEXTS } from "../shared/texts";
import { CustomerForm } from "./CustomerForm";
import { CustomerList } from "./CustomerList";
import { CUSTOMER_TEXTS } from "./texts";

// Admin screen: shipment recipients of the account (FTW-199).
export function CustomersPage({ accessToken }: { accessToken: string }) {
  const t = useTexts(CUSTOMER_TEXTS);
  const { remove: deleteText } = useTexts(SHARED_TEXTS);
  const { customers: title } = useTexts(SHELL_TEXTS);
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState<Customer | "new" | null>(null);
  const [deleting, setDeleting] = useState<Customer | null>(null);
  const [query, setQuery] = useState("");
  const customers = useQuery({ queryKey: ["customers"], queryFn: () => fetchCustomers(accessToken) });
  const remove = useMutation({
    mutationFn: (id: string) => deleteCustomer(accessToken, id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["customers"] });
      setDeleting(null);
    },
  });

  let content;
  if (customers.isPending) {
    content = <Loader label={t.loading} />;
  } else if (customers.isError && !customers.data) {
    content = <ErrorState message={t.notLoaded} onRetry={() => void customers.refetch()} />;
  } else if (customers.data?.length === 0) {
    content = (
      <EmptyState
        icon={buildingIcon}
        title={t.empty}
        action={{ label: t.addFirst, onClick: () => setEditing("new") }}
      >
        {t.emptyText}
      </EmptyState>
    );
  } else {
    const found = (customers.data ?? []).filter(({ name, email, phone }) => matches(query, name, email, phone));
    content = (
      <>
        <div className="fp-list-tools">
          <SearchBox label={t.searchLabel} value={query} onChange={setQuery} />
        </div>
        {found.length > 0 ? <CustomerList customers={found} onEdit={setEditing} onDelete={setDeleting} /> : <NothingFound />}
      </>
    );
  }

  return (
    <>
      <TopBar title={title}>
        <Button type="button" onClick={() => setEditing("new")}>
          {t.create}
        </Button>
      </TopBar>
      <div className="fp-content">{content}</div>
      {editing && (
        <CustomerForm
          // A new key resets the form when another customer is opened.
          key={editing === "new" ? "new" : editing.id}
          accessToken={accessToken}
          customer={editing === "new" ? undefined : editing}
          onClose={() => setEditing(null)}
        />
      )}
      {deleting && (
        <ConfirmDialog
          title={t.deleteTitle}
          message={t.deleteText(deleting.name)}
          confirmLabel={deleteText}
          danger
          busy={remove.isPending}
          error={remove.error && (remove.error instanceof ApiError && remove.error.code === "CUSTOMER_HAS_TRIPS" ? t.hasTrips : t.notDeleted)}
          onCancel={() => setDeleting(null)}
          onConfirm={() => remove.mutate(deleting.id)}
        />
      )}
    </>
  );
}
