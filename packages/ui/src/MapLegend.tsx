import { useId } from "react";
import { MAP_STATES, VehicleMapState } from "./VehicleMapState";

export interface MapLegendProps {
  /** Optional heading text. Defaults to "Map legend". */
  title?: string;
  /** Heading level for document outline integration. Defaults to "h2". */
  headingLevel?: "h2" | "h3" | "h4" | "h5" | "h6";
}

export function MapLegend({ title = "Map legend", headingLevel: Heading = "h2" }: MapLegendProps) {
  const headingId = useId();

  return (
    <div className="fp-map-legend" aria-labelledby={headingId}>
      <Heading id={headingId} className="fp-map-legend__title">
        {title}
      </Heading>
      <ul className="fp-map-legend__list" role="list">
        {MAP_STATES.map(({ state }) => (
          <li key={state} className="fp-map-legend__item">
            <VehicleMapState state={state} />
          </li>
        ))}
      </ul>
    </div>
  );
}
