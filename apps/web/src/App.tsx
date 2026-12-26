import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { useSession, type Session } from "./auth/useSession";
import type { Me } from "./model/user";
import type { Vehicle, VehicleState } from "./model/vehicle";
import { ApiError } from "./services/apiClient";
import { restoreVehicle } from "./services/vehicleService";
import { fetchMe } from "./services/userService";
import { fetchFleetSummary } from "./services/fleetSummaryService";
import bellIcon from "./assets/bell.svg";
import { AppShell } from "./shell/AppShell";
import { TopBar } from "./shell/TopBar";
import { menuFor, type Navigate, type Page } from "./shell/menu";
import { PhoneShell } from "./shell/PhoneShell";
import { usePage } from "./shell/usePage";
import { HistoryPage } from "./features/history/HistoryPage";
import { AccountPage } from "./features/account/AccountPage";
import { PaymentPending } from "./features/signup/PaymentPending";
import { SignupLayout } from "./features/signup/SignupLayout";
import { LiveMapPage } from "./features/map/LiveMapPage";
import { AlertsPage } from "./features/alerts/AlertsPage";
import { useLivePositions } from "./features/map/useLivePositions";
import { UsersPage } from "./features/users/UsersPage";
import { SubscriptionPage } from "./features/subscription/SubscriptionPage";
import { AddVehicleForm } from "./features/vehicles/AddVehicleForm";
import { MyVehiclePage } from "./features/vehicles/MyVehiclePage";
import { VehicleListView } from "./features/vehicles/VehicleListView";
import { useVehicleList } from "./features/vehicles/useVehicleList";
import { CustomersPage } from "./features/customers/CustomersPage";
import { RoutesPage } from "./features/routes/RoutesPage";
import { TripsPage } from "./features/trips/TripsPage";
import { Opening } from "./features/opening/Opening";
import type { OpeningKind } from "./features/opening/playOpening";
import { isPhoneApp, remember, wasSeen } from "./features/welcome/memory";
import { RoleWelcome } from "./features/welcome/RoleWelcome";

/** The opening is for each time that the app opens, not for a page that is loaded again. */
const OPENED = "fleetpulse-opened";
// index.html says if the user comes from the sign-in page.
const firstOpening = (): OpeningKind =>
  document.documentElement.hasAttribute("data-city") ? "login" : sessionStorage.getItem(OPENED) ? "again" : "start";

interface VehiclesPageProps {
  page: Page;
  title: string;
  accessToken: string;
  me: Me;
  onSignIn: () => void;
  onNavigate: Navigate;
}

const ROLES: Record<Me["role"], string> = {
  ACCOUNT_ADMIN: "Account admin",
  VEHICLE_OWNER: "Vehicle owner",
  DRIVER: "Driver",
};
const PLANS: Record<Me["plan"], string> = { PERSONAL: "Personal", FLEET: "Fleet", BUSINESS: "Business" };

function restoreErrorMessage(error: unknown): string {
  const code = error instanceof ApiError ? error.code : undefined;
  if (code === "PLAN_LIMIT_REACHED") {
    const { maxVehicles, maxGpsVehicles } = (error as ApiError).details ?? {};
    return maxGpsVehicles === undefined
      ? `Your plan allows ${String(maxVehicles)} vehicles. Change your plan or archive another vehicle.`
      : `You paid for ${String(maxGpsVehicles)} GPS vehicles. Pay for one more or archive another GPS vehicle.`;
  }
  if (code === "ACCOUNT_READ_ONLY") return "Your account is read-only until the payment is made.";
  return "Could not restore the vehicle. Try again.";
}

// Figma operator app screens 4 (Live map) and 11 (Vehicles), both fed by the same hooks.
function VehiclesPage({ page, title, accessToken, me, onSignIn, onNavigate }: VehiclesPageProps) {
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
  // The four counters come from the GraphQL endpoint (FTW-44), refreshed about every 15 s
  // (the gateway allows 60 requests per minute). A failed refresh keeps the last numbers:
  // TanStack Query keeps the data of the query when the refetch fails.
  const summary = useQuery({
    queryKey: ["fleetSummary"],
    queryFn: () => fetchFleetSummary(accessToken),
    refetchInterval: 15_000,
    enabled: withCounters,
  });
  const total = vehicles.rows.length;
  const list = (
    <VehicleListView
      variant="table"
      state={vehicles.state}
      rows={vehicles.rows}
      onRetry={vehicles.retry}
      onSignIn={onSignIn}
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
        {withCounters && (
          <>
            <span className="fp-counter">
              <strong>{summary.data?.vehicles ?? "—"}</strong> vehicles
            </span>
            <span className="fp-counter fp-counter--online">
              <strong>{summary.data?.online ?? "—"}</strong> online
            </span>
            <span className="fp-counter fp-counter--trip">
              <strong>{summary.data?.onTrip ?? "—"}</strong> on trip
            </span>
            <span className="fp-counter fp-counter--alert">
              <strong>{summary.data?.activeAlerts ?? "—"}</strong> alerts
            </span>
            <button type="button" className="fp-bell" aria-label="Notifications" onClick={() => onNavigate("alerts")}>
              <span className="fp-icon" style={{ maskImage: `url("${bellIcon}")` }} aria-hidden="true" />
            </button>
          </>
        )}
      </TopBar>
      <LiveMapPage
        state={vehicles.state}
        rows={vehicles.rows}
        connected={connected}
        role={me.role}
        canShareLinks={me.canShareLinks}
        // The admin of a fleet is not in the vehicle: only Personal and the owner carry the phone (FTW-241).
        canUsePhoneGps={me.plan === "PERSONAL" || me.role === "VEHICLE_OWNER"}
        accessToken={accessToken}
        query={query}
        onNavigate={onNavigate}
        onRetry={vehicles.retry}
        onSignIn={onSignIn}
      />
    </>
  );
}

export function App() {
  const session = useSession();
  const [welcomed, setWelcomed] = useState(false);
  const [opening, setOpening] = useState<OpeningKind | null>(firstOpening);
  // Role, plan and account status are read once after login (FTW-182).
  const me = useQuery({
    queryKey: ["me"],
    queryFn: () => fetchMe(session.accessToken ?? ""),
    enabled: session.accessToken !== null,
    // Role and plan do not change during the session: no refetch on focus or remount.
    staleTime: Infinity,
    // An unpaid account opens by itself when the payment is confirmed (FTW-83).
    refetchInterval: (query) => (query.state.data?.accountStatus === "PENDING_PAYMENT" ? 5_000 : false),
  });

  // The login page is Keycloak's (FTW-136); the app only waits for the redirect and for /v1/me.
  const user = session.status === "signedIn" ? me.data : undefined;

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
  // Only when the first load fails: a later failed refetch keeps the data already on screen.
  if (me.isLoadingError) {
    return (
      <main className="fp-splash">
        <div>
          <p role="alert">Could not load your account.</p>
          <Button type="button" onClick={() => void me.refetch()}>
            Try again
          </Button>
          <Button type="button" variant="secondary" onClick={session.signOut}>
            Logout
          </Button>
        </div>
      </main>
    );
  }
  // The first time of each user on a phone (FTW-294).
  const welcome = user !== undefined && !welcomed && user.accountStatus !== "PENDING_PAYMENT" && isPhoneApp() && !wasSeen(user.userId);
  return (
    <>
      {user && (
        <div className="fp-app" inert={welcome}>
          <Account session={session} accessToken={session.accessToken ?? ""} me={user} />
        </div>
      )}
      {welcome && (
        <RoleWelcome
          me={user}
          onDone={() => {
            remember(user.userId);
            setWelcomed(true);
            setOpening("login");
          }}
        />
      )}
      {opening && (
        <Opening
          kind={opening}
          ready={user !== undefined}
          flies={!welcome && user?.accountStatus !== "PENDING_PAYMENT"}
          onDone={() => {
            sessionStorage.setItem(OPENED, "yes");
            setOpening(null);
          }}
        />
      )}
    </>
  );
}

interface AccountProps {
  session: Session;
  accessToken: string;
  me: Me;
}

/** The app of a signed-in user, with the menu of the role and the plan. */
function Account({ session, accessToken, me }: AccountProps) {
  const [page, setPage, vehicleId] = usePage();

  // Unpaid account (FTW-184): no menu and no map, only the payment screen (FTW-185).
  if (me.accountStatus === "PENDING_PAYMENT") {
    return (
      <SignupLayout step={3}>
        <PaymentPending accessToken={accessToken}>
          <Button type="button" variant="secondary" onClick={session.signOut}>
            Logout
          </Button>
        </PaymentPending>
      </SignupLayout>
    );
  }

  const menu = menuFor(me);
  // A page that is not in the menu of the user cannot be opened: it falls back to the home page.
  const current = menu.find((item) => item.id === page) ?? menu[0];
  const currentPage = current.id;

  const detail = `${ROLES[me.role]} · ${PLANS[me.plan]}`;

  const content =
    currentPage === "alerts" ? (
      <AlertsPage accessToken={accessToken} phone={me.role === "DRIVER"} onSignIn={session.signIn} />
    ) : currentPage === "history" ? (
      <HistoryPage token={accessToken} plan={me.plan} initial={vehicleId} />
    ) : currentPage === "account" ? (
      <AccountPage session={session} me={me} detail={detail} />
    ) : currentPage === "users" ? (
      <UsersPage accessToken={accessToken} />
    ) : currentPage === "trips" ? (
      <TripsPage accessToken={accessToken} />
    ) : currentPage === "routes" ? (
      <RoutesPage accessToken={accessToken} />
    ) : currentPage === "customers" ? (
      <CustomersPage accessToken={accessToken} />
    ) : currentPage === "subscription" ? (
      <SubscriptionPage accessToken={accessToken} />
    ) : (
      <VehiclesPage
        page={currentPage}
        title={current.label}
        accessToken={accessToken}
        me={me}
        onSignIn={session.signIn}
        onNavigate={setPage}
      />
    );

  // The driver app keeps the phone layout of the Figma owner-driver file on every screen size (FTW-183).
  if (me.role === "DRIVER") {
    return (
      <PhoneShell title={current.label} menu={menu} page={currentPage} onNavigate={setPage}>
        {content}
      </PhoneShell>
    );
  }
  return (
    <AppShell
      menu={menu}
      page={currentPage}
      onNavigate={setPage}
      userName={session.userName}
      userDetail={detail}
      onSignOut={session.signOut}
    >
      {content}
    </AppShell>
  );
}
