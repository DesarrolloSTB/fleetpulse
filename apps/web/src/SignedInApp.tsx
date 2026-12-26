import { Button } from "@fleetpulse/ui";
import type { Session } from "./auth/useSession";
import type { Me } from "./model/user";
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
import { SosBand } from "./features/sos/SosBand";
import { VehiclesPage } from "./features/vehicles/VehiclesPage";
import { CustomersPage } from "./features/customers/CustomersPage";
import { RoutesPage } from "./features/routes/RoutesPage";
import { TripsPage } from "./features/trips/TripsPage";

const ROLES: Record<Me["role"], string> = {
  ACCOUNT_ADMIN: "Account admin",
  VEHICLE_OWNER: "Vehicle owner",
  DRIVER: "Driver",
};
const PLANS: Record<Me["plan"], string> = { PERSONAL: "Personal", FLEET: "Fleet", BUSINESS: "Business" };

interface SignedInAppProps {
  session: Session;
  accessToken: string;
  me: Me;
}

/** The app of a signed-in user, with the menu of the role and the plan. */
export function SignedInApp({ session, accessToken, me }: SignedInAppProps) {
  const [page, setPage, vehicleId, day] = usePage();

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
      <AlertsPage
        accessToken={accessToken}
        role={me.role}
        phone={me.role === "DRIVER"}
        vehicleId={vehicleId}
        onNavigate={setPage}
        onSignIn={session.signIn}
      />
    ) : currentPage === "history" ? (
      <HistoryPage token={accessToken} plan={me.plan} initial={vehicleId} initialDay={day} />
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
    <>
      <SosBand accessToken={accessToken} me={me} />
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
    </>
  );
}
