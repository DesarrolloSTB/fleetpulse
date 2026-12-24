import { Button } from "@fleetpulse/ui";
import keyIcon from "../../assets/key.svg";
import logoutIcon from "../../assets/logout.svg";
import type { Session } from "../../auth/useSession";
import type { Me } from "../../model/user";
import { TopBar } from "../../shell/TopBar";
import { EmergencyContactForm } from "./EmergencyContactForm";

export interface AccountPageProps {
  session: Session;
  me: Me;
  /** Role and plan, for example "Account admin · Fleet". */
  detail: string;
}

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

// View: "Android · 19 Account" of the Figma owner-driver file, for every role (FTW-241).
export function AccountPage({ session, me, detail }: AccountPageProps) {
  const initials = me.name
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
  // The driver app has its own title: the phone shell already has the heading of the page.
  const driver = me.role === "DRIVER";
  return (
    <>
      {!driver && <TopBar title="Account" />}
      <div className="fp-content fp-account">
        {driver && (
          <p className="fp-phone-title" aria-hidden="true">
            Account
          </p>
        )}
        <div className="fp-account__who">
          <span className="fp-account__avatar" aria-hidden="true">
            {initials}
          </span>
          <span>
            <strong>{me.name}</strong>
            <small>{session.email}</small>
            <small>{detail}</small>
          </span>
        </div>
        <button type="button" className="fp-account__row" onClick={session.changePassword}>
          <Icon src={keyIcon} />
          Change password
          <span aria-hidden="true">›</span>
        </button>
        {me.role === "ACCOUNT_ADMIN" && me.plan === "PERSONAL" && (
          <EmergencyContactForm accessToken={session.accessToken ?? ""} />
        )}
        <Button type="button" variant="secondary" className="fp-account__logout" onClick={session.signOut}>
          <Icon src={logoutIcon} />
          Log out
        </Button>
      </div>
    </>
  );
}
