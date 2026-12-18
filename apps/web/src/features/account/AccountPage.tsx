import { Button } from "@fleetpulse/ui";
import bellIcon from "../../assets/bell.svg";
import keyIcon from "../../assets/key.svg";
import logoutIcon from "../../assets/logout.svg";
import { useVehicleList } from "../vehicles/useVehicleList";

export interface AccountPageProps {
  accessToken: string;
  name: string;
  onSignOut: () => void;
}

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

// Figma owner-driver "Android · 19 Account". Only Log out works for now; the rest comes with later tasks.
export function AccountPage({ accessToken, name, onSignOut }: AccountPageProps) {
  const plate = useVehicleList(accessToken).rows[0]?.plate;
  const initials = name
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();
  return (
    <div className="fp-account">
      <p className="fp-phone-title" aria-hidden="true">
        Account
      </p>
      <div className="fp-account__who">
        <span className="fp-account__avatar" aria-hidden="true">
          {initials}
        </span>
        <span>
          <strong>{name}</strong>
          <small>{plate ? `Driver · ${plate}` : "Driver"}</small>
        </span>
      </div>
      <ul className="fp-account__menu">
        {[
          { icon: keyIcon, label: "Change password" },
          { icon: bellIcon, label: "Notifications" },
        ].map((item) => (
          <li key={item.label}>
            <button type="button" className="fp-account__row" disabled>
              <Icon src={item.icon} />
              {item.label}
              <span aria-hidden="true">›</span>
            </button>
          </li>
        ))}
      </ul>
      <Button type="button" variant="secondary" className="fp-account__logout" onClick={onSignOut}>
        <Icon src={logoutIcon} />
        Log out
      </Button>
    </div>
  );
}
