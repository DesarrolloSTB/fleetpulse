import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { useSession } from "./auth/useSession";
import { fetchMe } from "./services/userService";
import { Opening } from "./features/opening/Opening";
import type { OpeningKind } from "./features/opening/playOpening";
import { useLanguage } from "./features/shared/language";
import { ErrorState } from "./features/shared/ListStates";
import { SHARED_TEXTS } from "./features/shared/texts";
import { isPhoneApp, remember, wasSeen } from "./features/welcome/memory";
import { RoleWelcome } from "./features/welcome/RoleWelcome";
import { SignedInApp } from "./SignedInApp";
import { SHELL_TEXTS } from "./shell/texts";

/** The opening is for each time that the app opens, not for a page that is loaded again. */
const OPENED = "fleetpulse-opened";
// index.html says if the user comes from the sign-in page.
const firstOpening = (): OpeningKind =>
  document.documentElement.hasAttribute("data-city") ? "login" : sessionStorage.getItem(OPENED) ? "again" : "start";

export function App() {
  const session = useSession();
  const [language] = useLanguage();
  const t = SHELL_TEXTS[language];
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
        <ErrorState message={session.error ?? ""} onRetry={session.signIn} />
      </main>
    );
  }
  // Only when the first load fails: a later failed refetch keeps the data already on screen.
  if (me.isLoadingError) {
    return (
      <main className="fp-splash">
        <div className="fp-state">
          <p role="alert">{t.accountNotLoaded}</p>
          <Button type="button" onClick={() => void me.refetch()}>
            {SHARED_TEXTS[language].tryAgain}
          </Button>
          <Button type="button" variant="secondary" onClick={session.signOut}>
            {t.logOut}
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
          <SignedInApp session={session} accessToken={session.accessToken ?? ""} me={user} covered={welcome || opening !== null} />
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
