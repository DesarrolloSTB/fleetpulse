import type { Role, User } from "../../model/user";
import { FormGroup } from "../shared/FormRows";
import { useTexts } from "../shared/language";
import "../shared/toggle.css";
import { PERMISSIONS, type Permission } from "./permissions";
import { USER_TEXTS } from "./texts";

/** What the admin lets this user do. The role decides which options there are (FTW-345). */
export function PermissionFields({ role, user }: { role: Role; user?: User }) {
  const t = useTexts(USER_TEXTS);
  const options = Object.entries(PERMISSIONS[role]) as [Permission, boolean][];
  if (options.length === 0) return null;
  return (
    <FormGroup key={role} title={t.permissions}>
      {options.map(([name, atFirst]) => {
        const [title, text] = t.options[name];
        return (
          <label key={name} className="fp-field fp-option">
            <span>
              {title}
              <small id={`${name}-text`}>{text}</small>
            </span>
            <input
              type="checkbox"
              role="switch"
              className="fp-toggle"
              name={name}
              aria-label={title}
              aria-describedby={`${name}-text`}
              defaultChecked={user?.[name] ?? atFirst}
            />
          </label>
        );
      })}
    </FormGroup>
  );
}
