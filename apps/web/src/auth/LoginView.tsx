import { Button } from "@fleetpulse/ui";
import { Brand } from "../shell/AppShell";

export interface LoginViewProps {
  onSignIn: () => void;
  error?: string | null;
}

// View: only draws. The logic is in useSession. Card of the Figma login screen (FTW-135).
export function LoginView({ onSignIn, error }: LoginViewProps) {
  return (
    <main className="fp-login">
      <div className="fp-login__card">
        <Brand />
        <h1 className="fp-login__title">Sign in</h1>
        <p>Use your FleetPulse account to see your vehicles on the map.</p>
        {error ? (
          <p className="fp-login__error" role="alert">
            Sign in failed: {error}
          </p>
        ) : null}
        <Button type="button" onClick={onSignIn}>
          Sign in
        </Button>
      </div>
    </main>
  );
}
