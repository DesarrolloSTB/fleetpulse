import { Wordmark } from "@fleetpulse/ui";

/** While the session opens: the city of the sign-in page, and the logo that builds itself. */
export function Opening({ leaving = false }: { leaving?: boolean }) {
  return (
    <p className="fp-opening" role="status" data-leaving={leaving || undefined}>
      <Wordmark />
      <span>Signing in…</span>
    </p>
  );
}
