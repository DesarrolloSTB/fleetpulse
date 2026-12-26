import { Button } from "@fleetpulse/ui";
import type { ReactNode } from "react";

// Empty and error states of the admin lists, with the same classes as UsersPage and VehicleListView.

export function ErrorState({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div className="fp-state" role="alert">
      <p>{message}</p>
      <Button type="button" onClick={onRetry}>
        Retry
      </Button>
    </div>
  );
}

export function EmptyState({ icon, title, children }: { icon: string; title: string; children: ReactNode }) {
  return (
    <div className="fp-state">
      <span className="fp-state__icon" aria-hidden="true">
        <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} />
      </span>
      <p className="fp-state__title" role="status">
        {title}
      </p>
      <p>{children}</p>
    </div>
  );
}
