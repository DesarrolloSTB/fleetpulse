import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button, GlassPicker } from "@fleetpulse/ui";
import type { Me } from "../../model/user";
import type { Vehicle, VehicleState } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { restoreVehicle } from "../../services/vehicleService";
import { TopBar } from "../../shell/TopBar";
import type { Navigate } from "../../shell/menu";
import { useLanguage, type Language } from "../shared/language";
import { matches, NothingFound, SearchBox } from "../shared/SearchBox";
import { SHARED_TEXTS } from "../shared/texts";
import { AddVehicleForm } from "./AddVehicleForm";
import { ArchiveVehicle } from "./ArchiveVehicle";
import { VEHICLE_TEXTS } from "./texts";
import { VehicleListView } from "./VehicleListView";
import type { useVehicleList } from "./useVehicleList";

function restoreErrorMessage(error: unknown, language: Language): string {
  const t = VEHICLE_TEXTS[language];
  const code = error instanceof ApiError ? error.code : undefined;
  if (code === "PLAN_LIMIT_REACHED") {
    const { maxVehicles, maxGpsVehicles } = (error as ApiError).details ?? {};
    return maxGpsVehicles === undefined ? t.restoreLimit(String(maxVehicles)) : t.restoreGpsLimit(String(maxGpsVehicles));
  }
  if (code === "ACCOUNT_READ_ONLY") return SHARED_TEXTS[language].readOnly;
  return t.notRestored;
}

export interface VehiclesScreenProps {
  title: string;
  accessToken: string;
  me: Me;
  vehicles: ReturnType<typeof useVehicleList>;
  filter: VehicleState;
  onFilter: (state: VehicleState) => void;
  onSignIn: () => void;
  onNavigate: Navigate;
}

// Figma screen 11. Only the account admin can add, edit and archive vehicles (FTW-175, FTW-193, FTW-203); the API checks it again.
export function VehiclesScreen({ title, accessToken, me, vehicles, filter, onFilter, onSignIn, onNavigate }: VehiclesScreenProps) {
  const [language] = useLanguage();
  const t = VEHICLE_TEXTS[language];
  const isAdmin = me.role === "ACCOUNT_ADMIN";
  const active = filter === "ACTIVE";
  const [editing, setEditing] = useState<Vehicle | "new" | null>(null);
  const [archiving, setArchiving] = useState<{ id: string; plate: string } | null>(null);
  const [query, setQuery] = useState("");
  const queryClient = useQueryClient();
  const restore = useMutation({
    mutationFn: (id: string) => restoreVehicle(accessToken, id),
    onSuccess: () => Promise.all(["vehicles", "fleetSummary"].map((key) => queryClient.invalidateQueries({ queryKey: [key] }))),
  });
  const find = (id: string) => vehicles.data.find((vehicle) => vehicle.id === id) ?? null;
  const rows = vehicles.rows.filter(({ plate, model }) => matches(query, plate, model));

  return (
    <>
      <TopBar title={title}>
        <span className="fp-topbar__count">{t.count(vehicles.rows.length)}</span>
        {isAdmin && (
          <Button type="button" onClick={() => setEditing("new")}>
            {t.add}
          </Button>
        )}
      </TopBar>
      <div className="fp-content">
        <div className="fp-list-tools">
          {vehicles.rows.length > 1 && <SearchBox label={t.searchAll} value={query} onChange={setQuery} />}
          {isAdmin && (
            <GlassPicker
              label={t.filter}
              options={[
                { value: "ACTIVE", label: t.active },
                { value: "ARCHIVED", label: t.archived },
              ]}
              value={filter}
              onChange={(value) => {
                restore.reset();
                onFilter(value);
              }}
            />
          )}
        </div>
        {vehicles.rows.length > 0 && rows.length === 0 ? (
          <NothingFound />
        ) : (
          <VehicleListView
            variant="rows"
            state={vehicles.state}
            rows={rows}
            onRetry={vehicles.retry}
            onSignIn={onSignIn}
            onAdd={isAdmin && active ? () => setEditing("new") : undefined}
            actions={
              isAdmin && active
                ? ({ id, plate }) => [
                    { label: SHARED_TEXTS[language].edit, run: () => setEditing(find(id)) },
                    { label: t.seeOnMap, run: () => onNavigate("map", id) },
                    { label: t.archive, run: () => setArchiving({ id, plate }), danger: true },
                  ]
                : undefined
            }
            onRestore={isAdmin && !active ? (id) => restore.mutate(id) : undefined}
            restoringId={restore.isPending ? restore.variables : null}
            restoreError={restore.isError ? restoreErrorMessage(restore.error, language) : null}
          />
        )}
      </div>
      {editing && (
        <AddVehicleForm
          // A new key resets the form when another vehicle is opened.
          key={editing === "new" ? "new" : editing.id}
          accessToken={accessToken}
          vehicle={editing === "new" ? undefined : editing}
          withPeople={me.plan !== "PERSONAL"}
          onClose={() => setEditing(null)}
        />
      )}
      {archiving && <ArchiveVehicle accessToken={accessToken} {...archiving} onClose={() => setArchiving(null)} />}
    </>
  );
}
