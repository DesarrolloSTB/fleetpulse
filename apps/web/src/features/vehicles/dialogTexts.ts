import type { Vehicle } from "../../model/vehicle";
import type { Language } from "../shared/language";

const en = {
  add: "Add vehicle",
  edit: "Edit vehicle",
  vehicle: "Vehicle",
  plate: "Plate",
  type: "Type",
  types: { CAR: "Car", PICKUP: "Pickup", TRUCK: "Truck", BUS: "Bus", MOTORCYCLE: "Motorcycle" } satisfies Record<Vehicle["type"], string>,
  model: "Model",
  speedLimit: "Speed limit (km/h)",
  device: "GPS device",
  phone: "Phone",
  phoneHelp: "Log in to the Android app on that phone and turn on Phone GPS.",
  imei: "IMEI of the GPS device (optional)",
  imeiHelp: "Leave it empty until the technician installs the GPS.",
  plateTaken: "This plate is already registered.",
  imeiTaken: "This IMEI is already registered. Check the digits on the device label.",
  limit: (count: string) => `You reached your limit of ${count} vehicles. Pay for more in Subscription.`,
  gpsLimit: (count: string) => `You paid for ${count} GPS vehicles. Pay for one more or use a phone.`,
  notSaved: "Could not save the vehicle. Try again.",
  archive: "Archive",
  archiveTitle: "Archive vehicle",
  archiveText: (plate: string) =>
    `Archive ${plate}? Its history, alerts and past trips stay, and its GPS is freed. This frees a vehicle slot in your plan; if you want to lower your paid count, change it in Subscription.`,
  hasTrips: "This vehicle has active or planned trips. End them before archiving.",
  hasSos: "Attend the SOS of this vehicle first.",
  notArchived: "Could not archive the vehicle. Try again.",
};

/** The texts of the window to add, edit or archive a vehicle. */
export const VEHICLE_DIALOG_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    add: "Agregar vehículo",
    edit: "Editar vehículo",
    vehicle: "Vehículo",
    plate: "Placa",
    type: "Tipo",
    types: { CAR: "Auto", PICKUP: "Camioneta", TRUCK: "Camión", BUS: "Bus", MOTORCYCLE: "Moto" },
    model: "Modelo",
    speedLimit: "Límite de velocidad (km/h)",
    device: "Equipo GPS",
    phone: "Teléfono",
    phoneHelp: "Inicia sesión en la app de Android de ese teléfono y enciende GPS del teléfono.",
    imei: "IMEI del equipo GPS (opcional)",
    imeiHelp: "Déjalo vacío hasta que el técnico instale el GPS.",
    plateTaken: "Esta placa ya está registrada.",
    imeiTaken: "Este IMEI ya está registrado. Revisa los números en la etiqueta del equipo.",
    limit: (count) => `Llegaste a tu límite de ${count} vehículos. Paga por más en Suscripción.`,
    gpsLimit: (count) => `Pagaste por ${count} vehículos con GPS. Paga por uno más o usa un teléfono.`,
    notSaved: "No se pudo guardar el vehículo. Intenta de nuevo.",
    archive: "Archivar",
    archiveTitle: "Archivar vehículo",
    archiveText: (plate) =>
      `¿Archivar ${plate}? Su historial, sus alertas y sus viajes se quedan, y su GPS queda libre. Esto libera un lugar en tu plan; si quieres pagar por menos vehículos, cámbialo en Suscripción.`,
    hasTrips: "Este vehículo tiene viajes activos o planificados. Termínalos antes de archivarlo.",
    hasSos: "Primero atiende el SOS de este vehículo.",
    notArchived: "No se pudo archivar el vehículo. Intenta de nuevo.",
  },
};
