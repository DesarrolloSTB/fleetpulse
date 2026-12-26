import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import buildingIcon from "../../assets/building.svg";
import type { Customer } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { deleteCustomer, fetchCustomers } from "../../services/customerService";
import { TopBar } from "../../shell/TopBar";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { CustomerForm } from "./CustomerForm";

function deleteError(error: unknown): string {
  return error instanceof ApiError && error.code === "CUSTOMER_HAS_TRIPS"
    ? "This customer has trips and cannot be deleted."
    : "Could not delete the customer. Try again.";
}

// Admin screen: shipment recipients of the account (FTW-199).
export function CustomersPage({ accessToken }: { accessToken: string }) {
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState<Customer | "new" | null>(null);
  const [deleting, setDeleting] = useState<Customer | null>(null);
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
    content = <Loader label="Loading customers…" />;
  } else if (customers.isError && !customers.data) {
    content = <ErrorState message="Could not load the customers." onRetry={() => void customers.refetch()} />;
  } else if (customers.data?.length === 0) {
    content = (
      <EmptyState
        icon={buildingIcon}
        title="No customers yet."
        action={{ label: "Add your first customer", onClick: () => setEditing("new") }}
      >
        Add the recipients of your deliveries here.
      </EmptyState>
    );
  } else {
    content = (
      <table className="fp-table">
        <caption className="fp-sr-only">Customers</caption>
        <thead>
          <tr>
            {["Name", "Email", "Phone"].map((column) => (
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
          {customers.data?.map((customer) => (
            <tr key={customer.id}>
              <td data-label="Name">{customer.name}</td>
              <td data-label="Email">{customer.email ?? "—"}</td>
              <td data-label="Phone">{customer.phone ?? "—"}</td>
              <td>
                <div className="fp-actions">
                  <Button type="button" variant="secondary" onClick={() => setEditing(customer)}>
                    Edit
                  </Button>
                  <Button type="button" variant="secondary" onClick={() => setDeleting(customer)}>
                    Delete
                  </Button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    );
  }

  return (
    <>
      <TopBar title="Customers">
        <Button type="button" onClick={() => setEditing("new")}>
          New customer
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
          title="Delete customer"
          message={`Delete ${deleting.name ?? "this customer"}?`}
          confirmLabel="Delete"
          danger
          busy={remove.isPending}
          error={remove.error ? deleteError(remove.error) : null}
          onCancel={() => setDeleting(null)}
          onConfirm={() => remove.mutate(deleting.id)}
        />
      )}
    </>
  );
}
