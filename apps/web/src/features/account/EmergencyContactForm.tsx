import type { FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Loader } from "@fleetpulse/ui";
import { fetchEmergencyContact, saveEmergencyContact, type EmergencyContact } from "../../services/emergencyContactService";
import { useTexts } from "../shared/language";
import { ErrorState } from "../shared/ListStates";
import { ACCOUNT_TEXTS } from "./texts";

const KEY = ["emergency-contact"];
const FIELDS = [
  { name: "name", type: "text", maxLength: 150 },
  { name: "phone", type: "tel", maxLength: 30 },
  { name: "email", type: "email", maxLength: 255 },
] as const;

/** Who gets the SOS of a Personal account (FTW-186). */
export function EmergencyContactForm({ accessToken }: { accessToken: string }) {
  const t = useTexts(ACCOUNT_TEXTS);
  const queryClient = useQueryClient();
  const contact = useQuery({ queryKey: KEY, queryFn: () => fetchEmergencyContact(accessToken) });
  const save = useMutation({
    mutationFn: (input: EmergencyContact) => saveEmergencyContact(accessToken, input),
    onSuccess: (saved) => queryClient.setQueryData(KEY, saved),
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name)).trim();
    save.mutate({ name: text("name"), phone: text("phone"), email: text("email") });
  }

  if (contact.isPending) return <Loader label={t.loading} />;
  if (contact.isLoadingError) {
    return <ErrorState message={t.notLoaded} onRetry={() => void contact.refetch()} />;
  }
  return (
    <form className="fp-account__contact" aria-label={t.contact} onSubmit={submit}>
      <h2>{t.contact}</h2>
      <p>{t.contactText}</p>
      {FIELDS.map(({ name, type, maxLength }) => (
        <label key={name}>
          {t[name]}
          <input className="fp-input" name={name} type={type} maxLength={maxLength} required defaultValue={contact.data?.[name]} />
        </label>
      ))}
      {save.isSuccess && <p role="status">{t.saved}</p>}
      {save.isError && <p role="alert">{t.notSaved}</p>}
      <Button type="submit" disabled={save.isPending}>
        {t.save}
      </Button>
    </form>
  );
}
