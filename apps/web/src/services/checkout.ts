/** Only HTTPS checkout and portal URLs are opened; anything else is ignored. */
export function isCheckoutUrl(url: string | null | undefined): url is string {
  if (!url) return false;
  try {
    return new URL(url).protocol === "https:";
  } catch {
    return false;
  }
}

/** Stripe sends the customer back with ?checkout=success; its webhook updates the account a moment later. */
export const cameBackPaid = () => new URLSearchParams(window.location.search).get("checkout") === "success";

/** Another change was made after the payment: "Payment received" must not stay (FTW-283). */
export const forgetPayment = () => window.history.replaceState(window.history.state, "", window.location.pathname);

/** Opens the Stripe Checkout Session or Customer Portal in the current tab. */
export function openCheckout(url: string): void {
  window.location.assign(url);
}
