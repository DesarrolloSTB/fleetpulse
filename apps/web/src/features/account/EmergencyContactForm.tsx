import type { FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { fetchEmergencyContact, saveEmergencyContact, type EmergencyContact } from "../../services/emergencyContactService";

const KEY = ["emergency-contact"];
const FIELDS = [
  { name: "name", label: "Name", type: "text", maxLength: 150 },
  { name: "phone", label: "Phone", type: "tel", maxLength: 30 },
  { name: "email", label: "Email", type: "email", maxLength: 255 },
] as const;

/** Who gets the SOS of a Personal account (FTW-186). */
export function EmergencyContactForm({ accessToken }: { accessToken: string }) {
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

  if (contact.isPending) return <p role="status">Loading emergency contact…</p>;
  if (contact.isLoadingError) {
    return (
      <div>
        <p role="alert">Could not load the emergency contact.</p>
        <Button type="button" onClick={() => void contact.refetch()}>
          Try again
        </Button>
      </div>
    );
  }
  return (
    <form className="fp-account__contact" aria-label="Emergency contact" onSubmit={submit}>
      <h2>Emergency contact</h2>
      <p>When you send an SOS, this person gets an email with a link to the vehicle on the map.</p>
      {FIELDS.map(({ name, label, type, maxLength }) => (
        <label key={name}>
          {label}
          <input className="fp-input" name={name} type={type} maxLength={maxLength} required defaultValue={contact.data?.[name]} />
        </label>
      ))}
      {save.isSuccess && <p role="status">Emergency contact saved.</p>}
      {save.isError && <p role="alert">Could not save the emergency contact. Try again.</p>}
      <Button type="submit" disabled={save.isPending}>
        Save contact
      </Button>
    </form>
  );
}
