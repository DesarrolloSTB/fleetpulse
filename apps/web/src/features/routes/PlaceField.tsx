import { useRef, useState, type KeyboardEvent } from "react";
import type { FoundPlace } from "../../services/placeService";
import { useTexts } from "../shared/language";
import { PLAN_TEXTS } from "./planTexts";
import { placeOf, type KnownStart, type RoutePlace } from "./routeDraft";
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
  /** The places that the system knows. They show until the person writes. */
  known?: KnownStart[];
  onFocus: () => void;
  onPlace: (place: RoutePlace | null) => void;
  onRename: (name: string) => void;
}

const areaOf = ({ name, street, city, province }: FoundPlace) => [street, city, province].filter((part) => part && part !== name).join(", ");

// View: one end of a route. The person writes a place and chooses it, or taps the map and the name comes alone (FTW-342).
export function PlaceField({ accessToken, letter, label, place, note, next, known = [], onFocus, onPlace, onRename }: PlaceFieldProps) {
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

  function choose(chosen: RoutePlace) {
    // First: leaving the field gives a name to the place that was there.
    close();
    onPlace(chosen);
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
    if (event.key === "Enter" && !search.looking && search.places[0]) choose(placeOf(search.places[0]));
  }

  const offered = next && !search.wanted ? known : [];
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
      {offered.length > 0 && (
        <div className="fp-end__found" onMouseDown={(event) => event.preventDefault()}>
          {offered.map(({ why, place: start }) => (
            <button type="button" key={why} onClick={() => choose(start)}>
              {why}
              {start.name && <small>{start.name}</small>}
            </button>
          ))}
        </div>
      )}
      {search.wanted && (
        // The field keeps the focus, or it would close the list before the tap.
        <div className="fp-end__found" onMouseDown={(event) => event.preventDefault()}>
          {state && <p role="status">{state}</p>}
          {search.places.map((found) => (
            <button type="button" key={`${found.lat} ${found.lon}`} onClick={() => choose(placeOf(found))}>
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
