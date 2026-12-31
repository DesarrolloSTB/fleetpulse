import type { Language } from "../shared/language";

const en = {
  empty: "What do you want to know?",
  emptyText: "Ask about the closed alerts of your vehicles, or how to use FleetPulse. The answers can have mistakes: check what is important.",
  conversation: "Questions and answers",
  question: "Your question",
  placeholder: "Write your question…",
  send: "Send",
  waiting: "Looking for the answer…",
  unavailable: "The assistant is not available now. Try again later.",
  notAllowed: "Your account cannot use the assistant. It needs the Business plan with its payment up to date.",
  failed: "Could not get an answer. Try again.",
};

export const ASSISTANT_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    empty: "¿Qué quieres saber?",
    emptyText: "Pregunta por las alertas cerradas de tus vehículos o cómo usar FleetPulse. Las respuestas pueden tener errores: revisa lo importante.",
    conversation: "Preguntas y respuestas",
    question: "Tu pregunta",
    placeholder: "Escribe tu pregunta…",
    send: "Enviar",
    waiting: "Buscando la respuesta…",
    unavailable: "El asistente no está disponible ahora. Intenta más tarde.",
    notAllowed: "Tu cuenta no puede usar el asistente. Necesita el plan Business con el pago al día.",
    failed: "No se pudo obtener una respuesta. Intenta de nuevo.",
  },
};
