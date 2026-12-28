// Light/dark button at the top right (Figma "Theme toggle"). keycloak.v2 follows the OS;
// the choice made here is saved and wins.
const root = document.documentElement;
// The phone app has its own storage, so it sends its theme in the address (FTW-294).
const saved = new URLSearchParams(location.search).get("fp_theme") ?? localStorage.getItem("fleetpulse-theme");
// Before the first drawing, so a dark page never starts white. keycloak.v2 changes it again below.
if (saved) root.classList.toggle("pf-v5-theme-dark", saved === "dark");

const svg = (body) =>
  `<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${body}</svg>`;
const moon = svg('<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>');
const sun = svg(
  '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/>',
);

// The card goes away while Keycloak answers. A wrong password brings it back with the new page.
addEventListener("submit", (event) => root.classList.toggle("fp-leaving", !event.defaultPrevented));
addEventListener("pageshow", () => root.classList.remove("fp-leaving"));

document.addEventListener("DOMContentLoaded", () => {
  const button = document.createElement("button");
  button.type = "button";
  button.id = "fp-theme-toggle";
  const labels = root.lang === "es" ? ["Cambiar al tema oscuro", "Cambiar al tema claro"] : ["Switch to dark mode", "Switch to light mode"];
  const apply = (dark) => {
    root.classList.toggle("pf-v5-theme-dark", dark);
    button.innerHTML = dark ? sun : moon;
    button.setAttribute("aria-label", labels[Number(dark)]);
  };
  // After the dark mode script of keycloak.v2.
  apply(saved ? saved === "dark" : root.classList.contains("pf-v5-theme-dark"));
  button.addEventListener("click", () => {
    const dark = !root.classList.contains("pf-v5-theme-dark");
    localStorage.setItem("fleetpulse-theme", dark ? "dark" : "light");
    apply(dark);
  });
  document.body.append(button);
});
