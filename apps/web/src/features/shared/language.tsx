import { createContext, useContext, useLayoutEffect, useMemo, useState, type ReactNode } from "react";
import type { Language } from "@fleetpulse/ui";

export type { Language };

const LANGUAGE = "fleetpulse-language";

export const savedLanguage = (): Language => (localStorage.getItem(LANGUAGE) === "es" ? "es" : "en");

const LanguageContext = createContext<[Language, (language: Language) => void]>(["en", () => {}]);

/** The language of the app, English by default. The choice stays on this device (FTW-315). */
export function LanguageProvider({ children }: { children: ReactNode }) {
  const [language, setLanguage] = useState(savedLanguage);
  // Screen readers pick their voice with it.
  useLayoutEffect(() => {
    document.documentElement.lang = language;
  }, [language]);
  const value = useMemo<[Language, (language: Language) => void]>(
    () => [
      language,
      (next) => {
        localStorage.setItem(LANGUAGE, next);
        setLanguage(next);
      },
    ],
    [language],
  );
  return <LanguageContext value={value}>{children}</LanguageContext>;
}

export const useLanguage = () => useContext(LanguageContext);
/** The texts of a feature in the language of the app. */
export const useTexts = <T,>(texts: Record<Language, T>): T => texts[useLanguage()[0]];
