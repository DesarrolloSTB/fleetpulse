import { useTexts } from "../shared/language";
import { VehicleListView, type VehicleListViewProps } from "../vehicles/VehicleListView";
import { MAP_TEXTS } from "./texts";

export type SignalFilter = keyof (typeof MAP_TEXTS)["en"]["filters"];

export interface LiveVehicleListProps extends Omit<VehicleListViewProps, "variant"> {
  filter: SignalFilter;
  onFilter: (filter: SignalFilter) => void;
}

/** View: the vehicles of the live map and the filter of their state (FTW-178). */
export function LiveVehicleList({ filter, onFilter, ...list }: LiveVehicleListProps) {
  const t = useTexts(MAP_TEXTS);
  return (
    <>
      <div className="fp-livemap__heading">
        <h2>{t.vehicles}</h2>
        <select
          className="fp-livemap__filter"
          aria-label={t.filter}
          value={filter}
          onChange={(event) => onFilter(event.target.value as SignalFilter)}
        >
          {Object.entries(t.filters).map(([id, label]) => (
            <option key={id} value={id}>
              {label}
            </option>
          ))}
        </select>
      </div>
      <VehicleListView variant="cards" {...list} />
    </>
  );
}
