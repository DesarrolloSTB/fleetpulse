import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { useSession, type Session } from "./auth/useSession";
import type { Me } from "./model/user";
import type { Vehicle, VehicleState } from "./model/vehicle";
import { fetchMe } from "./services/userService";
import { AppShell } from "./shell/AppShell";
import { menuFor } from "./shell/menu";
import { PhoneShell } from "./shell/PhoneShell";
import { usePage } from "./shell/usePage";
import { HistoryPage } from "./features/history/HistoryPage";
import { AccountPage } from "./features/account/AccountPage";
import { PaymentPending } from "./features/signup/PaymentPending";
import { SignupLayout } from "./features/signup/SignupLayout";
import { AlertsPage } from "./features/alerts/AlertsPage";
import { UsersPage } from "./features/users/UsersPage";
import { SubscriptionPage } from "./features/subscription/SubscriptionPage";
import { VehiclesPage } from "./features/vehicles/VehiclesPage";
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

const ROLES: Record<Me["role"], string> = {
  ACCOUNT_ADMIN: "Account admin",
  VEHICLE_OWNER: "Vehicle owner",
  DRIVER: "Driver",
};
const PLANS: Record<Me["plan"], string> = { PERSONAL: "Personal", FLEET: "Fleet", BUSINESS: "Business" };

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
