import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import { useSession } from "./auth/useSession";
import { AppShell, TopBar, type Page } from "./shell/AppShell";
import { LiveMapView } from "./features/map/LiveMapView";
import { useLivePositions } from "./features/map/useLivePositions";
import { VehicleListView } from "./features/vehicles/VehicleListView";
import { useVehicleList } from "./features/vehicles/useVehicleList";

interface VehiclesPageProps {
  page: Page;
  accessToken: string;
  onSignIn: () => void;
}

// Figma operator app screens 4 (Live map) and 11 (Vehicles), both fed by the same hooks.
function VehiclesPage({ page, accessToken, onSignIn }: VehiclesPageProps) {
  const vehicles = useVehicleList(accessToken);
  const connected = useLivePositions(accessToken, vehicles.rows.map((row) => row.id));
  const total = vehicles.rows.length;
  const online = vehicles.rows.filter((row) => row.status === "online").length;
  const list = (
    <VehicleListView
      variant={page === "map" ? "cards" : "table"}
      state={vehicles.state}
      rows={vehicles.rows}
      onRetry={vehicles.retry}
      onSignIn={onSignIn}
    />
  );

  if (page === "vehicles") {
    return (
      <>
        <TopBar title="Vehicles">
          <span className="fp-topbar__count">{total} vehicles</span>
        </TopBar>
        <div className="fp-content">{list}</div>
      </>
    );
  }
  return (
    <>
      <TopBar title="Live map">
        <span className="fp-counter">
          <strong>{total}</strong> vehicles
        </span>
        <span className="fp-counter fp-counter--online">
          <strong>{online}</strong> online
        </span>
      </TopBar>
      <div className="fp-livemap">
        <aside className="fp-livemap__list" aria-label="Vehicle list">
          <h2 className="fp-livemap__heading">Vehicles ({total})</h2>
          {list}
        </aside>
        <LiveMapView rows={vehicles.rows} connected={connected} />
      </div>
    </>
  );
}

export function App() {
  const session = useSession();
  const [page, setPage] = useState<Page>("map");

  if (session.status === "error") {
    return (
      <main className="fp-splash">
        <div>
          <p role="alert">Sign in failed: {session.error}</p>
          <Button type="button" onClick={session.signIn}>
            Try again
          </Button>
        </div>
      </main>
    );
  }
  // The login page is Keycloak's (FTW-136); the app only waits for the redirect.
  if (session.status !== "signedIn" || session.accessToken === null) {
    return (
      <p className="fp-splash" role="status">
        Signing in…
      </p>
    );
  }

  return (
    <AppShell page={page} onNavigate={setPage} userName={session.userName} onSignOut={session.signOut}>
      <VehiclesPage page={page} accessToken={session.accessToken} onSignIn={session.signIn} />
    </AppShell>
  );
}
