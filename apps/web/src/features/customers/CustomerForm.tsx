import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button, liquidGlass } from "@fleetpulse/ui";
import type { Customer, CustomerInput } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { createCustomer, updateCustomer } from "../../services/customerService";

function errorMessage(error: unknown): string {
  switch (error instanceof ApiError ? error.code : undefined) {
    case "CUSTOMER_NAME_TAKEN":
      return "This customer name is already used.";
    default:
      return "Could not save the customer. Try again.";
  }
}

export interface CustomerFormProps {
  accessToken: string;
  /** The customer to edit; without it the form adds a new customer. */
  customer?: Customer;
  onClose: () => void;
}

// View: side panel to add or edit a customer (FTW-199).
export function CustomerForm({ accessToken, customer, onClose }: CustomerFormProps) {
  const queryClient = useQueryClient();
  const [name, setName] = useState(customer?.name ?? "");
  const save = useMutation({
    mutationFn: (input: CustomerInput) =>
      customer?.id ? updateCustomer(accessToken, customer.id, input) : createCustomer(accessToken, input),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["customers"] });
      onClose();
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const email = String(form.get("email") ?? "").trim();
    const phone = String(form.get("phone") ?? "").trim();
    save.mutate({ name: String(form.get("name") ?? "").trim(), email: email || null, phone: phone || null });
  }

  const title = customer ? "Edit customer" : "New customer";
  return (
    <form className="fp-panel fp-glass" ref={liquidGlass} aria-label={title} onSubmit={submit}>
      <h2 className="fp-panel__title">{title}</h2>
      <label>
        Name
        <input name="name" required maxLength={150} value={name} onChange={(event) => setName(event.target.value)} />
      </label>
      <label>
        Email
        <input name="email" type="email" maxLength={255} defaultValue={customer?.email ?? ""} />
      </label>
      <label>
        Phone
        <input name="phone" type="tel" maxLength={30} defaultValue={customer?.phone ?? ""} />
      </label>
      {save.error && (
        <p className="fp-panel__error" role="alert">
          {errorMessage(save.error)}
        </p>
      )}
      <div className="fp-panel__actions">
        <Button type="button" variant="secondary" onClick={onClose}>
          Cancel
        </Button>
        <Button type="submit" disabled={save.isPending}>
          {customer ? "Save" : "Create customer"}
        </Button>
      </div>
    </form>
  );
}
