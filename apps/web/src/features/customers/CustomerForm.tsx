import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import buildingIcon from "../../assets/building.svg";
import type { Customer, CustomerInput } from "../../model/trips";
import { ApiError } from "../../services/apiClient";
import { createCustomer, updateCustomer } from "../../services/customerService";
import { Dialog } from "../shared/Dialog";
import { FormGroup, FormRow } from "../shared/FormRows";
import { initials } from "../shared/format";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { CUSTOMER_TEXTS } from "./texts";

export interface CustomerFormProps {
  accessToken: string;
  /** The customer to edit; without it the form adds a new customer. */
  customer?: Customer;
  onClose: () => void;
}

// View: panel to add or edit a customer (FTW-199, FTW-368).
export function CustomerForm({ accessToken, customer, onClose }: CustomerFormProps) {
  const t = useTexts(CUSTOMER_TEXTS);
  const shared = useTexts(SHARED_TEXTS);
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
    save.mutate({ name: name.trim(), email: email || null, phone: phone || null });
  }

  return (
    <Dialog
      title={customer ? t.edit : t.create}
      side={{
        picture: name.trim() ? initials(name) : <span className="fp-icon" style={{ maskImage: `url("${buildingIcon}")` }} />,
        subtitle: customer?.name,
      }}
      onClose={onClose}
      onSubmit={submit}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {shared.cancel}
          </Button>
          <Button type="submit" disabled={save.isPending}>
            {customer ? shared.save : t.add}
          </Button>
        </>
      }
    >
      <FormGroup title={t.contact}>
        <FormRow label={t.name}>
          <input name="name" required maxLength={150} value={name} onChange={(event) => setName(event.target.value)} />
        </FormRow>
        <FormRow label={t.email}>
          <input name="email" type="email" maxLength={255} placeholder={shared.optional} defaultValue={customer?.email ?? ""} />
        </FormRow>
        <FormRow label={t.phone}>
          <input name="phone" type="tel" maxLength={30} placeholder={shared.optional} defaultValue={customer?.phone ?? ""} />
        </FormRow>
      </FormGroup>
      {save.error && (
        <p className="fp-panel__error" role="alert">
          {save.error instanceof ApiError && save.error.code === "CUSTOMER_NAME_TAKEN" ? t.nameTaken : t.notSaved}
        </p>
      )}
    </Dialog>
  );
}
