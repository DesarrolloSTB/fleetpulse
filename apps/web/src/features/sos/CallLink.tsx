import type { ReactNode } from "react";

export const EMERGENCY_PHONE = "911";

export interface CallLinkProps {
  phone: string;
  /** Red, for the main action of the window. */
  danger?: boolean;
  children: ReactNode;
}

/** Opens the dialer with the number: the person confirms the call. In the Android app, tauri-plugin-phone-gps does it. */
export function CallLink({ phone, danger = false, children }: CallLinkProps) {
  return (
    <a className={`fp-call fp-button fp-button--${danger ? "danger" : "secondary"}`} href={`tel:${phone.replace(/[^\d+]/g, "")}`}>
      {children}
    </a>
  );
}
