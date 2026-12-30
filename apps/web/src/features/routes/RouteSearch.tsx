import swapIcon from "../../assets/swap.svg";
import type { SavedRoute } from "../../model/trips";
import { useTexts } from "../shared/language";
import { citiesOf, type RouteQuery } from "./routeSearch";
import { SEARCH_TEXTS } from "./searchTexts";

export interface RouteSearchProps {
  routes: SavedRoute[];
  query: RouteQuery;
  onChange: (query: RouteQuery) => void;
}

// View: from which city to which one, only with the cities of the saved routes (FTW-360).
export function RouteSearch({ routes, query, onChange }: RouteSearchProps) {
  const t = useTexts(SEARCH_TEXTS);
  const ends = [
    { end: "from", letter: "A", cities: citiesOf(routes) },
    { end: "to", letter: "B", cities: citiesOf(routes, query.from) },
  ] as const;
  return (
    <div className="fp-ends fp-route-search">
      {ends.map(({ end, letter, cities }) => (
        <label key={end} className="fp-end">
          <span className={`fp-end__letter fp-end__letter--${letter}`} aria-hidden="true">
            {letter}
          </span>
          <small>{t[end]}</small>
          <select aria-label={t[end]} value={query[end]} onChange={(event) => onChange({ ...query, [end]: event.target.value })}>
            <option value="">{t.anyCity}</option>
            {cities.map((city) => (
              <option key={city}>{city}</option>
            ))}
          </select>
        </label>
      ))}
      <button
        type="button"
        className="fp-route-search__swap"
        aria-label={t.swap}
        title={t.swap}
        disabled={!query.from && !query.to}
        onClick={() => onChange({ from: query.to, to: query.from })}
      >
        <span className="fp-icon" style={{ maskImage: `url("${swapIcon}")` }} aria-hidden="true" />
      </button>
    </div>
  );
}
