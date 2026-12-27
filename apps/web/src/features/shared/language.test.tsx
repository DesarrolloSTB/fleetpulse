import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { LanguageProvider, useLanguage } from "./language";

function Screen() {
  const [language, setLanguage] = useLanguage();
  return <button type="button" onClick={() => setLanguage("es")}>{language}</button>;
}
const open = () => render(<LanguageProvider><Screen /></LanguageProvider>);
const shown = () => screen.getByRole("button").textContent;

describe("LanguageProvider", () => {
  beforeEach(() => localStorage.clear());
  afterEach(cleanup);

  it("starts in English, changes at once and keeps the choice", () => {
    open();
    expect(shown()).toBe("en");
    expect(document.documentElement.lang).toBe("en");
    fireEvent.click(screen.getByRole("button"));
    expect(shown()).toBe("es");
    expect(document.documentElement.lang).toBe("es");
    cleanup();
    open();
    expect(shown()).toBe("es");
  });

  it("reads the language of the welcome, and ignores an unknown one", () => {
    localStorage.setItem("fleetpulse-language", "fr");
    open();
    expect(shown()).toBe("en");
  });
});
