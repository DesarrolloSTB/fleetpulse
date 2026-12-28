import { Button } from "@fleetpulse/ui";
import type { ReactNode } from "react";
import { useTexts } from "./language";
import { SHARED_TEXTS } from "./texts";

// Empty and error states of every list (FTW-232). The loading state is the Loader of packages/ui.

interface ErrorStateProps {
  message: string;
  onRetry: () => void;
  /** Another text for the button, such as "Sign in". */
  action?: string;
}

export function ErrorState({ message, onRetry, action }: ErrorStateProps) {
  const t = useTexts(SHARED_TEXTS);
  return (
    <div className="fp-state" role="alert">
      <p>{message}</p>
      <Button type="button" onClick={onRetry}>
        {action ?? t.tryAgain}
      </Button>
    </div>
  );
}

interface EmptyStateProps {
  icon: string;
  title: string;
  /** What to do next. */
  children: ReactNode;
  /** Only when the user can do it. */
  action?: { label: string; onClick: () => void };
}

export function EmptyState({ icon, title, children, action }: EmptyStateProps) {
  return (
    <div className="fp-state">
      <span className="fp-state__icon" aria-hidden="true">
        <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} />
      </span>
      <p className="fp-state__title" role="status">
        {title}
      </p>
      <p>{children}</p>
      {action && (
        <Button type="button" onClick={action.onClick}>
          {action.label}
        </Button>
      )}
    </div>
  );
}
