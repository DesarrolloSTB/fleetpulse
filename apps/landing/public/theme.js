// Sets light or dark before the first paint: the saved choice, or the one of the system (FTW-136).
// It is a file and not a script inside the page because the CSP of Caddy only allows files.
/* global document, localStorage, matchMedia */
const saved = localStorage.getItem("fleetpulse-theme");
const light = saved ? saved === "light" : matchMedia("(prefers-color-scheme: light)").matches;
document.documentElement.dataset.theme = light ? "light" : "dark";
