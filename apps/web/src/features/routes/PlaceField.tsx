import { useRef, useState, type KeyboardEvent } from "react";
import type { FoundPlace } from "../../services/placeService";
import { useTexts } from "../shared/language";
import { PLAN_TEXTS } from "./planTexts";
import { placeOf, type RoutePlace } from "./routeDraft";
import { usePlaceSearch } from "./usePlaceSearch";

export interface PlaceFieldProps {
  accessToken: string;
  /** The letter of its mark on the map. */
  letter: "A" | "B";
  label: string;
  /** Without a name when its address is not known. */
  place: RoutePlace | null;
  /** What is near, or that the address is on its way. */
  note?: string;
  /** The next tap on the map sets this one. */
  next: boolean;
  onFocus: () => void;
  onPlace: (place: RoutePlace | null) => void;
  onRename: (name: string) => void;
}

const areaOf = ({ name, street, city, province }: FoundPlace) => [street, city, province].filter((part) => part && part !== name).join(", ");

// View: one end of a route. The person writes a place and chooses it, or taps the map and the name comes alone (FTW-342).
export function PlaceField({ accessToken, letter, label, place, note, next, onFocus, onPlace, onRename }: PlaceFieldProps) {
  /** What the person writes now. Null out of the field, which then shows the place again. */
  const [text, setText] = useState<string | null>(null);
  const t = useTexts(PLAN_TEXTS);
  const field = useRef<HTMLInputElement>(null);
  const search = usePlaceSearch(accessToken, text ?? "");

  const written = text?.trim() ?? "";

  function leave() {
    // A place without an address takes what was written.
    if (written && place && !place.name) onRename(written);
    setText(null);
  }

  /** The keyboard of a phone covers the map: with a place, it goes away. */
  function close() {
    setText(null);
    field.current?.blur();
  }

  function choose(found: FoundPlace) {
    // First: leaving the field gives a name to the place that was there.
    close();
    onPlace(placeOf(found));
  }

  function callIt() {
    onRename(written);
    close();
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    // Enter would send the form, and Escape would close the window.
    if (event.key === "Enter" || (event.key === "Escape" && text)) event.preventDefault();
    if (event.key === "Escape") setText("");
    // While it looks, the list still has the places of the text before.
    if (event.key === "Enter" && !search.looking && search.places[0]) choose(search.places[0]);
  }

  let state = "";
  if (search.wanted && search.places.length === 0)
    state = search.looking ? t.looking : search.failed ? t.notSearched : t.notFound;
  return (
    <div className={`fp-end${next ? " fp-end--next" : ""}`}>
      <span className={`fp-end__letter fp-end__letter--${letter}`} aria-hidden="true">{letter}</span>
      <input
        ref={field}
        aria-label={label}
        value={text ?? place?.name ?? ""}
        maxLength={80}
        autoComplete="off"
        enterKeyHint="search"
        placeholder={place ? place.name || t.writeName : t.search}
        onFocus={({ currentTarget }) => {
          onFocus();
          setText("");
          // The list opens under the field, and the keyboard of a phone takes the lower half.
          currentTarget.closest(".fp-ends")?.scrollIntoView({ block: "start" });
        }}
        onBlur={leave}
        onKeyDown={onKeyDown}
        onChange={(event) => setText(event.target.value)}
      />
      {place && (
        <button type="button" className="fp-end__clear" aria-label={t.remove(label)} onClick={() => onPlace(null)}>
          ×
        </button>
      )}
      {note && <small>{note}</small>}
      {search.wanted && (
        // The field keeps the focus, or it would close the list before the tap.
        <div className="fp-end__found" onMouseDown={(event) => event.preventDefault()}>
          {state && <p role="status">{state}</p>}
          {search.places.map((found) => (
            <button type="button" key={`${found.lat} ${found.lon}`} onClick={() => choose(found)}>
              {found.name}
              <small>{areaOf(found)}</small>
            </button>
          ))}
          {place && (
            <button type="button" onClick={callIt}>
              {t.callIt(written)}
            </button>
          )}
        </div>
      )}
    </div>
  );
}
