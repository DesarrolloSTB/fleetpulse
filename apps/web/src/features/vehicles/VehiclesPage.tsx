import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import type { Me } from "../../model/user";
import type { Vehicle, VehicleState } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { restoreVehicle } from "../../services/vehicleService";
import { TopBar } from "../../shell/TopBar";
import type { Navigate, Page } from "../../shell/menu";
import { AlertsBell } from "../alerts/AlertsBell";
import { FleetCounters } from "../map/FleetCounters";
import { LiveMapPage } from "../map/LiveMapPage";
import { useLivePositions } from "../map/useLivePositions";
import { AddVehicleForm } from "./AddVehicleForm";
import { MyVehiclePage } from "./MyVehiclePage";
import { VehicleListView } from "./VehicleListView";
import { useVehicleList } from "./useVehicleList";

interface VehiclesPageProps {
  page: Page;
  title: string;
  accessToken: string;
  me: Me;
  onSignIn: () => void;
  onNavigate: Navigate;
}

function restoreErrorMessage(error: unknown): string {
  const code = error instanceof ApiError ? error.code : undefined;
  if (code === "PLAN_LIMIT_REACHED") {
    const { maxVehicles, maxGpsVehicles } = (error as ApiError).details ?? {};
    return maxGpsVehicles === undefined
      ? `You reached your limit of ${String(maxVehicles)} vehicles. Pay for more in Subscription or archive another vehicle.`
      : `You paid for ${String(maxGpsVehicles)} GPS vehicles. Pay for one more or archive another GPS vehicle.`;
  }
  if (code === "ACCOUNT_READ_ONLY") return "Your account is read-only until the payment is made.";
  return "Could not restore the vehicle. Try again.";
}

// Figma operator app screens 4 (Live map) and 11 (Vehicles), both fed by the same hooks.
export function VehiclesPage({ page, title, accessToken, me, onSignIn, onNavigate }: VehiclesPageProps) {
  const [editing, setEditing] = useState<Vehicle | "new" | null>(null);
  const [vehicleState, setVehicleState] = useState<VehicleState>("ACTIVE");
  const [query, setQuery] = useState("");
  const isAdmin = me.role === "ACCOUNT_ADMIN";
  const activeFilter: VehicleState = page === "vehicles" && isAdmin ? vehicleState : "ACTIVE";
  const vehicles = useVehicleList(accessToken, activeFilter);
  const queryClient = useQueryClient();
  const restoreMutation = useMutation({
    mutationFn: (id: string) => restoreVehicle(accessToken, id),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["vehicles"] }),
        queryClient.invalidateQueries({ queryKey: ["fleetSummary"] }),
      ]);
    },
  });
  // The server refuses the live channel of an archived vehicle and closes the socket.
  const connected = useLivePositions(accessToken, activeFilter === "ACTIVE" ? vehicles.rows.map((row) => row.id) : []);
  // Fleet counters only for the account admin of Fleet or Business (FTW-182).
  const withCounters = isAdmin && me.plan !== "PERSONAL";
  const total = vehicles.rows.length;
  const list = (
    <VehicleListView
      variant="table"
      state={vehicles.state}
      rows={vehicles.rows}
      onRetry={vehicles.retry}
      onSignIn={onSignIn}
      onAdd={isAdmin && activeFilter === "ACTIVE" ? () => setEditing("new") : undefined}
      onEdit={isAdmin && activeFilter === "ACTIVE" ? (id) => setEditing(vehicles.data.find((vehicle) => vehicle.id === id) ?? null) : undefined}
      onRestore={isAdmin && activeFilter === "ARCHIVED" ? (id) => restoreMutation.mutate(id) : undefined}
      restoringId={restoreMutation.isPending ? restoreMutation.variables : null}
      restoreError={restoreMutation.isError ? restoreErrorMessage(restoreMutation.error) : null}
    />
  );

  if (me.role === "DRIVER") {
    return (
      <MyVehiclePage
        state={vehicles.state}
        rows={vehicles.rows}
        connected={connected}
        driverName={me.name}
        canShareLinks={me.canShareLinks}
        onRetry={vehicles.retry}
        onSignIn={onSignIn}
      />
    );
  }
  if (page === "vehicles") {
    return (
      <>
        <TopBar title={title}>
          <span className="fp-topbar__count">{total} vehicles</span>
          {/* Only the account admin can add, edit and archive vehicles (FTW-175, FTW-193, FTW-203); the API checks it again. */}
          {isAdmin && (
            <>
              <Button
                type="button"
                variant={vehicleState === "ACTIVE" ? "primary" : "secondary"}
                aria-pressed={vehicleState === "ACTIVE"}
                onClick={() => {
                  restoreMutation.reset();
                  setVehicleState("ACTIVE");
                }}
              >
                Active
              </Button>
              <Button
                type="button"
                variant={vehicleState === "ARCHIVED" ? "primary" : "secondary"}
                aria-pressed={vehicleState === "ARCHIVED"}
                onClick={() => {
                  restoreMutation.reset();
                  setVehicleState("ARCHIVED");
                }}
              >
                Archived
              </Button>
              <Button type="button" onClick={() => setEditing("new")}>
                Add vehicle
              </Button>
            </>
          )}
        </TopBar>
        <div className="fp-content">{list}</div>
        {editing && (
          <AddVehicleForm
            // A new key resets the form when another vehicle is opened.
            key={editing === "new" ? "new" : editing.id}
            accessToken={accessToken}
            vehicle={editing === "new" ? undefined : editing}
            onClose={() => setEditing(null)}
          />
        )}
      </>
    );
  }
  return (
    <>
      <TopBar title={title}>
        <input
          type="search"
          className="fp-input fp-topbar__search"
          aria-label="Search by plate"
          placeholder="Search plate"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
        />
        {withCounters && <FleetCounters accessToken={accessToken} />}
        <AlertsBell accessToken={accessToken} onNavigate={onNavigate} />
      </TopBar>
      <LiveMapPage
        state={vehicles.state}
        rows={vehicles.rows}
        connected={connected}
        role={me.role}
        canShareLinks={me.canShareLinks}
        hasTrips={me.plan !== "PERSONAL"}
        // The admin of a fleet is not in the vehicle: only Personal and the owner carry the phone (FTW-241).
        aboard={me.plan === "PERSONAL" || me.role === "VEHICLE_OWNER"}
        accessToken={accessToken}
        query={query}
        onNavigate={onNavigate}
        onRetry={vehicles.retry}
        onSignIn={onSignIn}
      />
    </>
  );
}
