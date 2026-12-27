import { useState, type ReactNode } from "react";
import { hasAuthParams, useAuth } from "react-oidc-context";
import { savedLanguage } from "../shared/language";
import { Opening } from "../opening/Opening";
import { Intro } from "./Intro";
import { isPhoneApp, remember, wasSeen } from "./memory";

/** The general welcome, the first time that the app opens on a phone without a session. */
export function Entrance({ children }: { children: ReactNode }) {
  const auth = useAuth();
  const [first] = useState(() => isPhoneApp() && !wasSeen("intro") && !hasAuthParams());
  const [leaving, setLeaving] = useState(false);
  // The app shows an error of the sign-in.
  if (!first || auth.isAuthenticated || auth.error) return children;
  if (auth.isLoading && !leaving) return <Opening kind="start" />;
  return (
    <Intro
      onSignIn={() => {
        // The map stays on the screen until the sign-in page, which has the same one.
        remember("intro");
        setLeaving(true);
        void auth.signinRedirect({ ui_locales: savedLanguage() });
      }}
    />
  );
}
