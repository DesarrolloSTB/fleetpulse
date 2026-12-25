import type { ButtonHTMLAttributes, ReactNode } from "react";

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  children: ReactNode;
  /** primary: main action (brand color). secondary: other actions (outlined). danger: deletes data (red). */
  variant?: "primary" | "secondary" | "danger";
}

// Styles live in components.css (fp-button classes), so the app only imports @fleetpulse/ui/styles.css.
export function Button({ children, variant = "primary", className, ...props }: ButtonProps) {
  const classes = ["fp-button", `fp-button--${variant}`, className].filter(Boolean).join(" ");
  return (
    <button className={classes} {...props}>
      {children}
    </button>
  );
}
