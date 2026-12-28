import mailIcon from "../../assets/mail.svg";
import moreIcon from "../../assets/more.svg";
import phoneIcon from "../../assets/phone.svg";
import type { Customer } from "../../model/trips";
import { SHELL_TEXTS } from "../../shell/texts";
import { initials } from "../shared/format";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { CUSTOMER_TEXTS } from "./texts";

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

export interface CustomerListProps {
  customers: Customer[];
  onEdit: (customer: Customer) => void;
  onDelete: (customer: Customer) => void;
}

// View: the customers like the contacts of a phone (FTW-281). On a small screen the phone and the email are round buttons.
export function CustomerList({ customers, onEdit, onDelete }: CustomerListProps) {
  const t = useTexts(CUSTOMER_TEXTS);
  const shared = useTexts(SHARED_TEXTS);
  const { customers: label } = useTexts(SHELL_TEXTS);
  return (
    <ul className="fp-people" aria-label={label}>
      {customers.map((customer) => {
        const { id, name = "", email, phone } = customer;
        const menu = `menu-${id}`;
        return (
          <li key={id} className="fp-customer">
            <span className="fp-people__avatar" aria-hidden="true">
              {initials(name)}
            </span>
            <span className="fp-people__name fp-customer__name">
              <strong>{name}</strong>
              <small>{phone ?? email ?? t.noContact}</small>
            </span>
            <span className="fp-customer__contact">
              {phone && (
                <a href={`tel:${phone.replace(/[^\d+]/g, "")}`} aria-label={t.call(name, phone)}>
                  <Icon src={phoneIcon} />
                  <span>{phone}</span>
                </a>
              )}
              {email && (
                <a className="fp-customer__email" href={`mailto:${email}`} aria-label={t.write(name, email)}>
                  <Icon src={mailIcon} />
                  <span>{email}</span>
                </a>
              )}
              {!phone && !email && (
                <button type="button" onClick={() => onEdit(customer)}>
                  {t.addContact}
                </button>
              )}
            </span>
            <button type="button" className="fp-customer__more" popoverTarget={menu} aria-label={t.more(name)}>
              <Icon src={moreIcon} />
            </button>
            <div className="fp-menu" id={menu} popover="auto">
              <button type="button" popoverTarget={menu} popoverTargetAction="hide" onClick={() => onEdit(customer)}>
                {shared.edit}
              </button>
              <button type="button" popoverTarget={menu} popoverTargetAction="hide" onClick={() => onDelete(customer)}>
                {shared.remove}
              </button>
            </div>
          </li>
        );
      })}
    </ul>
  );
}
