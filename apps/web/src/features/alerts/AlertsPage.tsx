import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { flushSync } from "react-dom";
import { Loader } from "@fleetpulse/ui";
import bellIcon from "../../assets/bell.svg";
import type { Alert } from "../../model/alert";
import type { Role } from "../../model/user";
import type { Navigate } from "../../shell/menu";
import { TopBar } from "../../shell/TopBar";
import { usePhone } from "../../shell/usePhone";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { useMinute } from "../shared/useMinute";
import { AlertDetail } from "./AlertDetail";
import { AlertFilterBar } from "./AlertFilterBar";
import { groupAlerts, NO_FILTERS, type AlertFilters } from "./alertList";
import { AlertRow } from "./AlertRow";
import { AlertsMap } from "./AlertsMap";
import { useAlerts } from "./useAlerts";

export interface AlertsPageProps {
  accessToken: string;
  role: Role;
  /** The driver app has its own title: the phone shell shows it. */
  phone: boolean;
  /** The vehicle that another screen chose, if any. */
  vehicleId?: string;
  onNavigate: Navigate;
  onSignIn: () => void;
}

function NoAlerts({ filters, onChange }: { filters: AlertFilters; onChange: (filters: AlertFilters) => void }) {
  if (filters.vehicleId || filters.type || filters.day) {
    return (
      <EmptyState
        icon={bellIcon}
        title="No alerts with these filters."
        action={{ label: "Clear filters", onClick: () => onChange({ ...NO_FILTERS, open: filters.open }) }}
      >
        Try another vehicle, type or day.
      </EmptyState>
    );
  }
  if (filters.open) {
    return (
      <EmptyState
        icon={bellIcon}
        title="No open alerts."
        action={{ label: "See all alerts", onClick: () => onChange({ ...NO_FILTERS, open: false }) }}
      >
        The closed alerts are in All.
      </EmptyState>
    );
  }
  return (
    <EmptyState icon={bellIcon} title="No alerts yet.">
      A new alert appears here by itself, for example when a vehicle loses its signal.
    </EmptyState>
  );
}

// View: the map fills the screen, and the list floats over it (FTW-279).
export function AlertsPage({ accessToken, role, phone, vehicleId = "", onNavigate, onSignIn }: AlertsPageProps) {
  const [filters, setFilters] = useState({ ...NO_FILTERS, vehicleId, open: vehicleId === "" });
  const [selected, setSelected] = useState<Alert | null>(null);
  const { loading, error, rows, vehicles, retry } = useAlerts(accessToken, filters);
  const small = usePhone() || phone;
  const list = useRef<HTMLDivElement>(null);
  useMinute();

  // On a phone the list starts in the middle: the finger takes it up, or down to see more map.
  useLayoutEffect(() => {
    const middle = list.current?.querySelector<HTMLElement>(".fp-alerts__middle");
    if (small && middle) list.current!.scrollTop = middle.offsetTop;
  }, [small]);

  // The focus goes back to the row, so a person with a keyboard continues there.
  const close = () => {
    const row = list.current?.querySelector<HTMLElement>("li [aria-pressed=true]");
    flushSync(() => setSelected(null));
    row?.focus();
  };

  useEffect(() => {
    if (!selected) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape" && !document.querySelector("dialog[open]")) close();
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [selected]);

  // The row of the list is newer than the one that was touched: it can be closed now.
  const chosen = rows.find(({ id }) => id === selected?.id) ?? selected;
  const vehicleOf = (alert: Alert) => vehicles.find(({ id }) => id === alert.vehicleId);
  return (
    <>
      {!phone && <TopBar title="Alerts" />}
      <div className={`fp-alerts${small ? " fp-alerts--small" : ""}${chosen ? " fp-alerts--chosen" : ""}`}>
        <AlertsMap alerts={rows} selectedId={chosen?.id} filterKey={JSON.stringify(filters)} small={small} onSelect={setSelected} />
        <div className="fp-alerts__scroll" ref={list}>
          <span className="fp-alerts__middle" />
          <section className="fp-alerts__panel" aria-label="Alert list">
            <AlertFilterBar
              filters={filters}
              vehicles={vehicles}
              count={rows.length}
              small={small}
              onChange={(next) => {
                setSelected(null);
                setFilters(next);
              }}
            />
            {loading && <Loader label="Loading alerts…" />}
            {error && (
              <ErrorState message={error.text} action={error.expired ? "Sign in" : undefined} onRetry={error.expired ? onSignIn : retry} />
            )}
            {!loading && !error && rows.length === 0 && <NoAlerts filters={filters} onChange={setFilters} />}
            {groupAlerts(rows).map(({ title, alerts }) => (
              <section className={title === "Emergency" ? "fp-alerts__group fp-alerts__group--sos" : "fp-alerts__group"} key={title}>
                <h2>{title}</h2>
                <ul>
                  {alerts.map((alert) => (
                    <AlertRow key={alert.id} alert={alert} plate={vehicleOf(alert)?.plate} selected={alert.id === chosen?.id} onSelect={setSelected} />
                  ))}
                </ul>
              </section>
            ))}
          </section>
        </div>
        {chosen && (
          <AlertDetail
            key={chosen.id}
            accessToken={accessToken}
            alert={chosen}
            vehicle={vehicleOf(chosen)}
            role={role}
            onNavigate={onNavigate}
            onClose={close}
          />
        )}
      </div>
    </>
  );
}
