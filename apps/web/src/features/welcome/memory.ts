import { isTauri } from "@tauri-apps/api/core";

const key = (who: string) => `fleetpulse-welcome-${who}`;

/** The welcome is only for the app on a phone or a tablet. The same width as usePhone. */
export const isPhoneApp = () => isTauri() && window.matchMedia("(max-width: 1023px)").matches;
/** "intro" is the general welcome. The others are the id of each user. */
export const wasSeen = (who: string) => localStorage.getItem(key(who)) !== null;
export const remember = (who: string) => localStorage.setItem(key(who), "seen");
