import { useTexts } from "./language";
import { SHARED_TEXTS } from "./texts";
import "./searchBox.css";

const plain = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();

/** True when one of the texts has the words of the search. Accents and capital letters are the same. */
export const matches = (query: string, ...texts: (string | null | undefined)[]) => texts.some((text) => text && plain(text).includes(plain(query.trim())));

/** With more rows than these, a list to choose from needs the search. */
export const MANY = 8;

export interface SearchBoxProps {
  /** What it finds by. */
  label: string;
  value: string;
  onChange: (query: string) => void;
}

/** The search over a list (FTW-368). */
export function SearchBox({ label, value, onChange }: SearchBoxProps) {
  return <input type="search" className="fp-input fp-search" aria-label={label} placeholder={label} value={value} onChange={(event) => onChange(event.target.value)} />;
}

/** In place of a list without results. */
export function NothingFound() {
  return <p className="fp-nothing" role="status">{useTexts(SHARED_TEXTS).nothingFound}</p>;
}
