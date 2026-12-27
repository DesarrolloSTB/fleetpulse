import { usePhone } from "./usePhone";

/**
 * The credit that the license of the map asks for, as the HTML of a Leaflet attribution: this package does not need
 * Leaflet. On a phone it is closed behind a small "i", so a touch by accident does not open its link (FTW-291).
 */
export function useMapCredit(name: string) {
  return `<details class="fp-credit"${usePhone() ? "" : " open"}><summary aria-label="${name}">i</summary><span>&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> contributors</span></details>`;
}
