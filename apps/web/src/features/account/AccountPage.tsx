import keyIcon from "../../assets/key.svg";
import logoutIcon from "../../assets/logout.svg";
import type { Session } from "../../auth/useSession";
import type { Me } from "../../model/user";
import { TopBar } from "../../shell/TopBar";
import { initials } from "../shared/format";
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
  const [role, plan] = detail.split(" · ");
  // The driver app has its own title: the phone shell shows it.
  const driver = me.role === "DRIVER";
  return (
    <>
      {!driver && <TopBar title="Account" />}
      <div className="fp-content fp-account">
        <section className="fp-account__who" aria-label="Your profile">
          <span className="fp-account__avatar" aria-hidden="true">
            {initials(me.name)}
          </span>
          <strong>{me.name}</strong>
          <small>{session.email}</small>
          <span className="fp-account__tags">
            <span className="fp-tag">{role}</span>
            <span className="fp-tag">{plan} plan</span>
          </span>
        </section>
        <div className="fp-account__actions">
          <button type="button" onClick={session.changePassword}>
            <Icon src={keyIcon} />
            Change password
          </button>
          <button type="button" onClick={session.signOut}>
            <Icon src={logoutIcon} />
            Log out
          </button>
        </div>
        {me.role === "ACCOUNT_ADMIN" && me.plan === "PERSONAL" && (
          <EmergencyContactForm accessToken={session.accessToken ?? ""} />
        )}
      </div>
    </>
  );
}
