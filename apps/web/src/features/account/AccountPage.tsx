import keyIcon from "../../assets/key.svg";
import logoutIcon from "../../assets/logout.svg";
import { GlassPicker } from "@fleetpulse/ui";
import type { Session } from "../../auth/useSession";
import type { Me } from "../../model/user";
import { SHELL_TEXTS } from "../../shell/texts";
import { TopBar } from "../../shell/TopBar";
import { initials } from "../shared/format";
import { useLanguage } from "../shared/language";
import { EmergencyContactForm } from "./EmergencyContactForm";
import { ACCOUNT_TEXTS } from "./texts";

export interface AccountPageProps {
  session: Session;
  me: Me;
}

const LANGUAGES = [
  { value: "en", label: "English" },
  { value: "es", label: "Español" },
] as const;

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

// View: "Android · 19 Account" of the Figma owner-driver file, for every role (FTW-241).
export function AccountPage({ session, me }: AccountPageProps) {
  const [language, setLanguage] = useLanguage();
  const t = ACCOUNT_TEXTS[language];
  const { account, roles, plans } = SHELL_TEXTS[language];
  // The driver app has its own title: the phone shell shows it.
  const driver = me.role === "DRIVER";
  return (
    <>
      {!driver && <TopBar title={account} />}
      <div className="fp-content fp-account">
        <section className="fp-account__who" aria-label={t.profile}>
          <span className="fp-account__avatar" aria-hidden="true">
            {initials(me.name)}
          </span>
          <strong>{me.name}</strong>
          <small>{session.email}</small>
          <span className="fp-account__tags">
            <span className="fp-tag">{roles[me.role]}</span>
            <span className="fp-tag">{t.plan(plans[me.plan])}</span>
          </span>
        </section>
        <div className="fp-account__actions">
          <button type="button" onClick={session.changePassword}>
            <Icon src={keyIcon} />
            {t.changePassword}
          </button>
          <button type="button" onClick={session.signOut}>
            <Icon src={logoutIcon} />
            {t.logOut}
          </button>
          <div className="fp-account__language">
            <span>{t.language}</span>
            <GlassPicker label={t.language} options={LANGUAGES} value={language} onChange={setLanguage} />
          </div>
        </div>
        {me.role === "ACCOUNT_ADMIN" && me.plan === "PERSONAL" && (
          <EmergencyContactForm accessToken={session.accessToken ?? ""} />
        )}
      </div>
    </>
  );
}
