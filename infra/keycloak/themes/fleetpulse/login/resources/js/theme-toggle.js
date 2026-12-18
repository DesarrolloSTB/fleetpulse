// Light/dark button at the top right (Figma "Theme toggle"). keycloak.v2 follows the OS;
// the choice made here is saved and wins. Runs after keycloak.v2's own dark mode script.
const svg = (body) =>
  `<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${body}</svg>`;
const moon = svg('<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>');
const sun = svg(
  '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/>',
);

document.addEventListener("DOMContentLoaded", () => {
  const root = document.documentElement;
  const button = document.createElement("button");
  button.type = "button";
  button.id = "fp-theme-toggle";
  const apply = (dark) => {
    root.classList.toggle("pf-v5-theme-dark", dark);
    button.innerHTML = dark ? sun : moon;
    button.setAttribute("aria-label", dark ? "Switch to light mode" : "Switch to dark mode");
  };
  const saved = localStorage.getItem("fleetpulse-theme");
  apply(saved ? saved === "dark" : root.classList.contains("pf-v5-theme-dark"));
  button.addEventListener("click", () => {
    const dark = !root.classList.contains("pf-v5-theme-dark");
    localStorage.setItem("fleetpulse-theme", dark ? "dark" : "light");
    apply(dark);
  });
  document.body.append(button);
});
