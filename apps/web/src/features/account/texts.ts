import type { Language } from "../shared/language";

const en = {
  profile: "Your profile",
  plan: (name: string) => `${name} plan`,
  changePassword: "Change password",
  logOut: "Log out",
  language: "Language",
  contact: "Emergency contact",
  contactText: "When you send an SOS, this person gets an email with a link to the vehicle on the map.",
  name: "Name",
  phone: "Phone",
  email: "Email",
  save: "Save contact",
  saved: "Emergency contact saved.",
  notSaved: "Could not save the emergency contact. Try again.",
  loading: "Loading emergency contact…",
  notLoaded: "Could not load the emergency contact.",
};

export const ACCOUNT_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    profile: "Tu perfil",
    plan: (name) => `Plan ${name}`,
    changePassword: "Cambiar contraseña",
    logOut: "Cerrar sesión",
    language: "Idioma",
    contact: "Contacto de emergencia",
    contactText: "Cuando envías un SOS, esta persona recibe un correo con un enlace al vehículo en el mapa.",
    name: "Nombre",
    phone: "Teléfono",
    email: "Correo",
    save: "Guardar contacto",
    saved: "Contacto de emergencia guardado.",
    notSaved: "No se pudo guardar el contacto de emergencia. Intenta de nuevo.",
    loading: "Cargando el contacto de emergencia…",
    notLoaded: "No se pudo cargar el contacto de emergencia.",
  },
};
