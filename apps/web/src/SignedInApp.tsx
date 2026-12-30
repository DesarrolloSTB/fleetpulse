import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import type { Session } from "./auth/useSession";
import type { Me } from "./model/user";
import { AppShell } from "./shell/AppShell";
import { menuFor } from "./shell/menu";
import { PhoneShell } from "./shell/PhoneShell";
import { SHELL_TEXTS } from "./shell/texts";
import { usePage } from "./shell/usePage";
import { useLanguage } from "./features/shared/language";
import { HistoryPage } from "./features/history/HistoryPage";
import { AccountPage } from "./features/account/AccountPage";
import { PaymentPending } from "./features/signup/PaymentPending";
import { SignupLayout } from "./features/signup/SignupLayout";
import { AssistantPage, type Turn } from "./features/assistant/AssistantPage";
import { AlertsPage } from "./features/alerts/AlertsPage";
import { UsersPage } from "./features/users/UsersPage";
import { SubscriptionPage } from "./features/subscription/SubscriptionPage";
import { SosBand } from "./features/sos/SosBand";
import { SosPhone } from "./features/sos/SosPhone";
import { VehiclesPage } from "./features/vehicles/VehiclesPage";
import { CustomersPage } from "./features/customers/CustomersPage";
import { RoutesPage } from "./features/routes/RoutesPage";
import { TripsPage } from "./features/trips/TripsPage";

interface SignedInAppProps {
  session: Session;
  accessToken: string;
  me: Me;
  /** The opening or the first windows are over the app: it does not ask for anything yet. */
  covered: boolean;
}

/** The app of a signed-in user, with the menu of the role and the plan. */
export function SignedInApp({ session, accessToken, me, covered }: SignedInAppProps) {
  const [page, setPage, vehicleId, day] = usePage();
  const [language] = useLanguage();
  const [turns, setTurns] = useState<Turn[]>([]);

  // Unpaid account (FTW-184): no menu and no map, only the payment screen (FTW-185).
  if (me.accountStatus === "PENDING_PAYMENT") {
    return (
      <SignupLayout step={3}>
        <PaymentPending accessToken={accessToken}>
          <Button type="button" variant="secondary" onClick={session.signOut}>
            {SHELL_TEXTS[language].logOut}
          </Button>
        </PaymentPending>
      </SignupLayout>
    );
  }

  const menu = menuFor(me, language);
  // A page that is not in the menu of the user cannot be opened: it falls back to the home page.
  const current = menu.find((item) => item.id === page) ?? menu[0];
  const currentPage = current.id;

  const { roles, plans } = SHELL_TEXTS[language];
  const detail = `${roles[me.role]} · ${plans[me.plan]}`;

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
      <HistoryPage token={accessToken} me={me} initial={vehicleId} initialDay={day} />
    ) : currentPage === "account" ? (
      <AccountPage session={session} me={me} />
    ) : currentPage === "users" ? (
      <UsersPage accessToken={accessToken} userId={me.userId} />
    ) : currentPage === "trips" ? (
      <TripsPage accessToken={accessToken} me={me} />
    ) : currentPage === "routes" ? (
      <RoutesPage accessToken={accessToken} />
    ) : currentPage === "customers" ? (
      <CustomersPage accessToken={accessToken} />
    ) : currentPage === "assistant" ? (
      <AssistantPage accessToken={accessToken} turns={turns} onTurns={setTurns} />
    ) : currentPage === "subscription" ? (
      <SubscriptionPage accessToken={accessToken} />
    ) : (
      <VehiclesPage
        // The map opens again with the vehicle of a notification.
        key={vehicleId}
        vehicleId={vehicleId}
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
      {/* In a Personal account the person in the vehicle is the admin. */}
      {me.plan !== "PERSONAL" && <SosPhone accessToken={accessToken} covered={covered} onOpen={(id) => setPage("map", id)} />}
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
