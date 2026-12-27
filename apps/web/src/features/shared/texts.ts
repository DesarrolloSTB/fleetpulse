import type { Language } from "./language";

const en = {
  cancel: "Cancel",
  close: "Close",
  tryAgain: "Try again",
  discardTitle: "Discard changes?",
  discardText: "What you wrote is not saved.",
  keepEditing: "Keep editing",
  discard: "Discard",
  copy: "Copy",
  copied: "Copied",
  share: "Share",
  qrCode: (to: string) => `QR code of the link to ${to}`,
  notSaved: "Could not save it. Try again.",
};

export const SHARED_TEXTS: Record<Language, typeof en> = {
  en,
  es: {
    cancel: "Cancelar",
    close: "Cerrar",
    tryAgain: "Intentar de nuevo",
    discardTitle: "¿Descartar los cambios?",
    discardText: "Lo que escribiste no está guardado.",
    keepEditing: "Seguir editando",
    discard: "Descartar",
    copy: "Copiar",
    copied: "Copiado",
    share: "Compartir",
    qrCode: (to) => `Código QR del enlace de ${to}`,
    notSaved: "No se pudo guardar. Intenta de nuevo.",
  },
};
