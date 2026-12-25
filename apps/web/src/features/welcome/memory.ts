import { isTauri } from "@tauri-apps/api/core";
import type { Language } from "./texts";

const key = (who: string) => `fleetpulse-welcome-${who}`;
const LANGUAGE = "fleetpulse-language";

/** The welcome is only for the app on a phone or a tablet. The same width as usePhone. */
export const isPhoneApp = () => isTauri() && window.matchMedia("(max-width: 1023px)").matches;
/** "intro" is the general welcome. The others are the id of each user. */
export const wasSeen = (who: string) => localStorage.getItem(key(who)) !== null;
export const remember = (who: string) => localStorage.setItem(key(who), "seen");

export const savedLanguage = (): Language => (localStorage.getItem(LANGUAGE) === "es" ? "es" : "en");
export const saveLanguage = (language: Language) => localStorage.setItem(LANGUAGE, language);
