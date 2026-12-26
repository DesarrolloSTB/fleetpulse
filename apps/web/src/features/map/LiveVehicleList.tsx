import { VehicleListView, type VehicleListViewProps } from "../vehicles/VehicleListView";

export type SignalFilter = "all" | "online" | "parked" | "stopped" | "no-signal";

const FILTERS: readonly { id: SignalFilter; label: string }[] = [
  { id: "all", label: "All statuses" },
  { id: "online", label: "Online" },
  { id: "parked", label: "Parked" },
  { id: "stopped", label: "Tracking stopped" },
  { id: "no-signal", label: "No signal" },
];

export interface LiveVehicleListProps extends Omit<VehicleListViewProps, "variant"> {
  filter: SignalFilter;
  onFilter: (filter: SignalFilter) => void;
}

/** View: the vehicles of the live map and the filter of their state (FTW-178). */
export function LiveVehicleList({ filter, onFilter, ...list }: LiveVehicleListProps) {
  return (
    <>
      <div className="fp-livemap__heading">
        <h2>Vehicles</h2>
        <select
          className="fp-livemap__filter"
          aria-label="Signal filter"
          value={filter}
          onChange={(event) => onFilter(event.target.value as SignalFilter)}
        >
          {FILTERS.map(({ id, label }) => (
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
