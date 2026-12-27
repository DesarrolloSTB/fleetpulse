import type { Language } from "../shared/language";
import type { SosStep } from "./useSendSos";

type Step = { title: string; text: string };

const en = {
  band: "Emergency",
  title: "Emergency SOS",
  theVehicle: "the vehicle",
  mute: "Mute",
  callDriver: "Call driver",
  noPhone: "No phone saved",
  call: (phone: string) => `Call ${phone}`,
  attend: "Mark as attended",
  attendTitle: (plate: string) => `Attend the SOS of ${plate}`,
  question: "What happened?",
  steps: {
    count: { title: "Sending an SOS", text: "Cancel it if you touched the button by mistake." },
    sending: { title: "Sending SOS…", text: "Stay calm, it takes a moment." },
    waiting: { title: "SOS not sent yet", text: "There is no connection. It keeps trying by itself." },
    sent: { title: "SOS sent", text: "It arrived. If you need help at once, call 911." },
    refused: { title: "The SOS could not be sent", text: "This vehicle is not assigned to you any more. If you need help, call 911." },
  } satisfies Record<SosStep, Step>,
  plate: "Plate",
  location: "Location",
  noLocation: "Not available",
  stopTrying: "Stop trying",
};

export const SOS_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    band: "Emergencia",
    title: "SOS de emergencia",
    theVehicle: "el vehículo",
    mute: "Silenciar",
    callDriver: "Llamar al conductor",
    noPhone: "Sin teléfono guardado",
    call: (phone) => `Llamar al ${phone}`,
    attend: "Marcar como atendido",
    attendTitle: (plate) => `Atender el SOS de ${plate}`,
    question: "¿Qué pasó?",
    steps: {
      count: { title: "Enviando un SOS", text: "Cancélalo si tocaste el botón por error." },
      sending: { title: "Enviando SOS…", text: "Mantén la calma, toma un momento." },
      waiting: { title: "El SOS aún no se envía", text: "No hay conexión. Se sigue intentando solo." },
      sent: { title: "SOS enviado", text: "Ya llegó. Si necesitas ayuda inmediata, llama al 911." },
      refused: { title: "No se pudo enviar el SOS", text: "Este vehículo ya no está asignado a ti. Si necesitas ayuda, llama al 911." },
    },
    plate: "Placa",
    location: "Ubicación",
    noLocation: "No disponible",
    stopTrying: "Dejar de intentar",
  },
};
