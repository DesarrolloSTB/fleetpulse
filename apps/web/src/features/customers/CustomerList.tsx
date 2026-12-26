import mailIcon from "../../assets/mail.svg";
import moreIcon from "../../assets/more.svg";
import phoneIcon from "../../assets/phone.svg";
import type { Customer } from "../../model/trips";

const Icon = ({ src }: { src: string }) => (
  <span className="fp-icon" style={{ maskImage: `url("${src}")` }} aria-hidden="true" />
);

const initials = (name: string) =>
  name
    .split(" ")
    .map((word) => word.charAt(0))
    .join("")
    .slice(0, 2)
    .toUpperCase();

export interface CustomerListProps {
  customers: Customer[];
  onEdit: (customer: Customer) => void;
  onDelete: (customer: Customer) => void;
}

// View: the customers like the contacts of a phone (FTW-281). On a small screen the phone and the email are round buttons.
export function CustomerList({ customers, onEdit, onDelete }: CustomerListProps) {
  return (
    <ul className="fp-customers" aria-label="Customers">
      {customers.map((customer) => {
        const { id, name = "", email, phone } = customer;
        const menu = `menu-${id}`;
        return (
          <li key={id} className="fp-customer">
            <span className="fp-customer__avatar" aria-hidden="true">
              {initials(name)}
            </span>
            <span className="fp-customer__name">
              <strong>{name}</strong>
              <small>{phone ?? email ?? "No phone or email"}</small>
            </span>
            <span className="fp-customer__contact">
              {phone && (
                <a href={`tel:${phone.replace(/[^\d+]/g, "")}`} aria-label={`Call ${name}: ${phone}`}>
                  <Icon src={phoneIcon} />
                  <span>{phone}</span>
                </a>
              )}
              {email && (
                <a className="fp-customer__email" href={`mailto:${email}`} aria-label={`Email ${name}: ${email}`}>
                  <Icon src={mailIcon} />
                  <span>{email}</span>
                </a>
              )}
              {!phone && !email && (
                <button type="button" onClick={() => onEdit(customer)}>
                  Add phone or email
                </button>
              )}
            </span>
            <button type="button" className="fp-customer__more" popoverTarget={menu} aria-label={`More actions for ${name}`}>
              <Icon src={moreIcon} />
            </button>
            <div className="fp-menu" id={menu} popover="auto">
              <button type="button" popoverTarget={menu} popoverTargetAction="hide" onClick={() => onEdit(customer)}>
                Edit
              </button>
              <button type="button" popoverTarget={menu} popoverTargetAction="hide" onClick={() => onDelete(customer)}>
                Delete
              </button>
            </div>
          </li>
        );
      })}
    </ul>
  );
}
