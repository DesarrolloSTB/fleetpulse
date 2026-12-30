import { useEffect, useRef, useState } from "react";
import { flushSync } from "react-dom";
import { Loader, MapSheet, usePhone } from "@fleetpulse/ui";
import bellIcon from "../../assets/bell.svg";
import type { Alert } from "../../model/alert";
import type { Role } from "../../model/user";
import type { Navigate } from "../../shell/menu";
import { TopBar } from "../../shell/TopBar";
import { usePanelEntry } from "../../shell/usePage";
import { EmptyState, ErrorState } from "../shared/ListStates";
import { useLanguage, useTexts } from "../shared/language";
import { useMinute } from "../shared/useMinute";
import { AlertDetail } from "./AlertDetail";
import { AlertFilterBar } from "./AlertFilterBar";
import { groupAlerts, isOpenSos, NO_FILTERS, type AlertFilters } from "./alertList";
import { AlertRow } from "./AlertRow";
import { AlertsMap } from "./AlertsMap";
import { ALERT_TEXTS } from "./texts";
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
  const t = useTexts(ALERT_TEXTS);
  if (filters.vehicleId || filters.type || filters.day) {
    return (
      <EmptyState
        icon={bellIcon}
        title={t.noMatch}
        action={{ label: t.clearFilters, onClick: () => onChange({ ...NO_FILTERS, open: filters.open }) }}
      >
        {t.noMatchText}
      </EmptyState>
    );
  }
  if (filters.open) {
    return (
      <EmptyState
        icon={bellIcon}
        title={t.noOpen}
        action={{ label: t.seeAll, onClick: () => onChange({ ...NO_FILTERS, open: false }) }}
      >
        {t.noOpenText}
      </EmptyState>
    );
  }
  return (
    <EmptyState icon={bellIcon} title={t.none}>
      {t.noneText}
    </EmptyState>
  );
}

// View: the map fills the screen, and the list floats over it (FTW-279).
export function AlertsPage({ accessToken, role, phone, vehicleId = "", onNavigate, onSignIn }: AlertsPageProps) {
  const [language] = useLanguage();
  const t = ALERT_TEXTS[language];
  const [filters, setFilters] = useState({ ...NO_FILTERS, vehicleId, open: vehicleId === "" });
  const [selected, setSelected] = useState<Alert | null>(null);
  const { loading, error, rows, vehicles, retry } = useAlerts(accessToken, filters);
  const small = usePhone() || phone;
  const view = useRef<HTMLDivElement>(null);
  useMinute();

  // The focus goes back to the row, so a person with a keyboard continues there.
  const close = () => {
    const row = view.current?.querySelector<HTMLElement>("li [aria-pressed=true]");
    flushSync(() => setSelected(null));
    row?.focus();
  };
  usePanelEntry(selected !== null, close);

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
  const list = (
    <>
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
      {loading && <Loader label={t.loading} />}
      {error && <ErrorState message={error.text} action={error.expired ? t.signIn : undefined} onRetry={error.expired ? onSignIn : retry} />}
      {!loading && !error && rows.length === 0 && <NoAlerts filters={filters} onChange={setFilters} />}
      {groupAlerts(rows, language).map(({ title, alerts }) => (
        <section className={isOpenSos(alerts[0]!) ? "fp-alerts__group fp-alerts__group--sos" : "fp-alerts__group"} key={title}>
          <h2>{title}</h2>
          <ul>
            {alerts.map((alert) => (
              <AlertRow key={alert.id} alert={alert} plate={vehicleOf(alert)?.plate} selected={alert.id === chosen?.id} onSelect={setSelected} />
            ))}
          </ul>
        </section>
      ))}
    </>
  );
  const map = <AlertsMap alerts={rows} selectedId={chosen?.id} filterKey={JSON.stringify(filters)} small={small} onSelect={setSelected} />;
  return (
    <>
      {!phone && <TopBar title={t.title} />}
      <div className={`fp-alerts ${small ? "fp-under-sheet fp-alerts--small" : "fp-map-page"}${chosen ? " fp-alerts--chosen" : ""}`} ref={view}>
        {small ? (
          <MapSheet label={t.list} view="list" map={map}>
            {list}
          </MapSheet>
        ) : (
          <>
            {map}
            <div className="fp-map-page__scroll">
              <section className="fp-map-page__panel" aria-label={t.list}>
                {list}
              </section>
            </div>
          </>
        )}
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
