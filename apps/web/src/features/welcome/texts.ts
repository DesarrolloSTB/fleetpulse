import type { Language } from "../shared/language";

/** Title, text and button. "{name}" is the first name of the user. */
type Text = readonly [title: string, text: string, button: string];

const en = {
  live: ["See every truck, every second.", "Your whole fleet on one live map.", ""],
  alerts: ["Know when something goes wrong.", "The alert shows which vehicle it is and where.", ""],
  link: ["Share the trip with a link.", "Your customer sees the truck on the map. No account needed.", ""],
  driver: ["Hi, {name}", "Let’s get this phone ready. It takes one minute.", "Start"],
  location: ["You decide when", "This phone shares nothing now. It shares only after you press Start.", "Allow location"],
  notifications: ["Always in control", "While you share, a notification stays on the phone, with SOS and Stop one touch away.", "Allow notifications"],
  battery: ["Put the phone away", "While you share, the truck keeps moving on the map with the screen off.", "Allow in background"],
  maker: ["Keep it awake", "This phone closes apps to save battery. In the next screen, turn on FleetPulse.", "Open the setting"],
  driverReady: ["You are ready", "Link this phone to your vehicle and press Start. Until then, it shares nothing.", "Go to my vehicle"],
  admin: ["Hi, {name}", "This is the live map of your company.", "Start"],
  fleet: ["Every vehicle, live", "Where it is and how fast it goes. You add them in Vehicles.", "Next"],
  team: ["To each one, their view", "A driver or an owner sees only their vehicles. You invite them in Users.", "Next"],
  adminAlerts: ["Alerts that matter", "Off route, too fast or no signal: Alerts shows which vehicle and where.", "Got it"],
  adminReady: ["Your fleet is ready", "From now on, the app opens on the live map.", "Open the live map"],
  owner: ["Hi, {name}", "Here you see only your vehicles, live.", "Start"],
  stats: ["See how they work", "Distance, time moving and top speed, day by day.", "Next"],
  ownerReady: ["That’s all", "Your vehicles are waiting on the map.", "See my vehicles"],
  personal: ["Hi, {name}", "Your vehicle, always at hand.", "Start"],
  source: ["Your phone or a GPS", "Either one can send the location. You choose it in Vehicles.", "Next"],
  personalAlerts: ["Alerts that matter", "Too fast or no signal: Alerts shows when it happened and where.", "Got it"],
  personalReady: ["You’re on the map", "Your vehicle is one touch away, wherever you are.", "Open my map"],
} satisfies Record<string, Text>;
export type TextId = keyof typeof en;

const es: Record<TextId, Text> = {
  live: ["Mira cada camión, cada segundo.", "Toda tu flota en un solo mapa en vivo.", ""],
  alerts: ["Entérate cuando algo sale mal.", "La alerta muestra qué vehículo es y dónde está.", ""],
  link: ["Comparte el viaje con un enlace.", "Tu cliente ve el camión en el mapa, sin crear una cuenta.", ""],
  driver: ["Hola, {name}", "Preparemos este teléfono. Toma un minuto.", "Empezar"],
  location: ["Tú decides cuándo", "Este teléfono no comparte nada ahora. Solo lo hace cuando tocas Iniciar.", "Permitir ubicación"],
  notifications: ["Siempre tienes el control", "Mientras compartes, un aviso queda en el teléfono, con SOS y Stop a un toque.", "Permitir avisos"],
  battery: ["Guarda el teléfono", "Mientras compartes, el camión sigue en el mapa con la pantalla apagada.", "Permitir en segundo plano"],
  maker: ["Que no se cierre", "Este teléfono cierra apps para ahorrar batería. En la siguiente pantalla, activa FleetPulse.", "Abrir el ajuste"],
  driverReady: ["Todo listo", "Vincula este teléfono a tu vehículo y toca Iniciar. Hasta entonces, no comparte nada.", "Ir a mi vehículo"],
  admin: ["Hola, {name}", "Este es el mapa en vivo de tu empresa.", "Empezar"],
  fleet: ["Cada vehículo, en vivo", "Dónde está y a qué velocidad va. Los agregas en Vehículos.", "Siguiente"],
  team: ["Cada quien ve lo suyo", "El conductor y el propietario ven solo sus vehículos. Los invitas en Usuarios.", "Siguiente"],
  adminAlerts: ["Alertas que importan", "Fuera de ruta, muy rápido o sin señal: Alertas muestra qué vehículo y dónde.", "Entendido"],
  adminReady: ["Tu flota está lista", "Desde ahora, la app abre en el mapa en vivo.", "Abrir el mapa"],
  owner: ["Hola, {name}", "Aquí ves solo tus vehículos, en vivo.", "Empezar"],
  stats: ["Mira cómo trabajan", "Distancia, tiempo en marcha y velocidad máxima, día por día.", "Siguiente"],
  ownerReady: ["Eso es todo", "Tus vehículos te esperan en el mapa.", "Ver mis vehículos"],
  personal: ["Hola, {name}", "Tu vehículo, siempre a la mano.", "Empezar"],
  source: ["Tu teléfono o un GPS", "Cualquiera puede enviar la ubicación. Lo eliges en Vehículos.", "Siguiente"],
  personalAlerts: ["Alertas que importan", "Muy rápido o sin señal: Alertas muestra cuándo pasó y dónde.", "Entendido"],
  personalReady: ["Ya estás en el mapa", "Tu vehículo a un toque, estés donde estés.", "Abrir mi mapa"],
};

export const TEXTS: Record<Language, Record<TextId, Text>> = { en, es };

const enWords = {
  signIn: "Sign in", skip: "Skip", later: "Not now", live: "Live", trip: "On trip · 42 km/h", offRoute: "Off route alert",
  left: "Truck 02 left its route", tooFast: "Speed alert", fast: "Your vehicle is at 104 km/h", delivery: "Your delivery", noAccount: "No account needed", idle: "Not sharing", start: "Start",
  tracking: "Tracking Truck 01", stop: "Stop", allowed: "Works in the background", speed: "Speed", state: "State", week: "Example of 7 days",
  phone: "This phone", phoneText: "Ready now", gps: "The GPS of my vehicle", gpsText: "When it is installed", driver: "Driver", owner: "Owner",
};
export type Words = typeof enWords;

export const WORDS: Record<Language, Words> = {
  en: enWords,
  es: {
    signIn: "Iniciar sesión", skip: "Saltar", later: "Ahora no", live: "En vivo", trip: "En viaje · 42 km/h", offRoute: "Alerta de desvío",
    left: "Truck 02 salió de su ruta", tooFast: "Alerta de velocidad", fast: "Tu vehículo va a 104 km/h", delivery: "Tu entrega", noAccount: "Sin crear una cuenta", idle: "Sin compartir", start: "Iniciar",
    tracking: "Tracking Truck 01", stop: "Stop", allowed: "Funciona en segundo plano", speed: "Velocidad", state: "Estado", week: "Ejemplo de 7 días",
    phone: "Este teléfono", phoneText: "Listo ahora", gps: "El GPS de mi vehículo", gpsText: "Cuando esté instalado", driver: "Conductor", owner: "Propietario",
  },
};
