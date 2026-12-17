import type { ReactNode } from "react";

export interface CardProps {
  children: ReactNode;
  /** Optional heading shown at the top of the card. */
  title?: string;
}

export function Card({ children, title }: CardProps) {
  return (
    <section className="fp-card">
      {title && <h2 className="fp-card__title">{title}</h2>}
      {children}
    </section>
  );
}
