import type { Language } from "../shared/language";

const en = {
  steps: ["Account", "GPS device", "Summary", "Payment"],
  stepsLabel: "Sign up steps",
  haveAccount: "Already have an account?",
  signIn: "Sign in",
  received: "Payment received",
  receivedText: "Your account opens in a few seconds.",
  complete: "Complete your payment",
  completeText: "Your account is created. It starts working when the payment is made.",
  deleted: "Accounts without payment are deleted after 7 days.",
};

export const SIGNUP_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    steps: ["Cuenta", "Equipo GPS", "Resumen", "Pago"],
    stepsLabel: "Pasos del registro",
    haveAccount: "¿Ya tienes una cuenta?",
    signIn: "Iniciar sesión",
    received: "Pago recibido",
    receivedText: "Tu cuenta se abre en unos segundos.",
    complete: "Completa tu pago",
    completeText: "Tu cuenta está creada. Empieza a funcionar cuando se haga el pago.",
    deleted: "Las cuentas sin pago se eliminan después de 7 días.",
  },
};
