import { divIcon } from "leaflet";
import { memo, useEffect, useMemo, useRef } from "react";
import { Marker, useMap } from "react-leaflet";
import type { Alert } from "../../model/alert";
import { BaseMap } from "../map/BaseMap";
import { showPlaces } from "../map/showPlaces";
import { useTexts } from "../shared/language";
import { ALERT_TYPES } from "./alertTypes";
import { ALERT_TEXTS } from "./texts";

const QUITO: [number, number] = [-0.18, -78.47];
/** What the detail covers on a computer, and with the bottom bar on a phone. In pixels. */
const DETAIL = 340;
const DETAIL_BELOW = 400;
const CLOSE_ZOOM = 16;

type PlacedAlert = Alert & { lat: number; lon: number };
const hasPlace = (alert: Alert): alert is PlacedAlert => alert.lat != null && alert.lon != null;

/** The icon of the type in a disc with its color. Only fixed values: no user text in this HTML. */
function pinIcon(type: Alert["type"], selected: boolean) {
  const { level, icon } = ALERT_TYPES[type];
  return divIcon({
    className: "fp-pin-anchor",
    html: `<span class="fp-pin fp-pin--${level}${selected ? " fp-pin--selected" : ""}"><span class="fp-icon" style="mask-image:url(&quot;${icon}&quot;)"></span></span>`,
    iconSize: [40, 40],
  });
}

interface AlertMarkerProps {
  alert: PlacedAlert;
  selected: boolean;
  onSelect: (alert: Alert) => void;
}

/** It renders again only when its own alert changes. */
const AlertMarker = memo(function AlertMarker({ alert, selected, onSelect }: AlertMarkerProps) {
  const icon = useMemo(() => pinIcon(alert.type, selected), [alert.type, selected]);
  const handlers = useMemo(() => ({ click: () => onSelect(alert) }), [alert, onSelect]);
  const label = useTexts(ALERT_TEXTS).types[alert.type];
  const { level } = ALERT_TYPES[alert.type];
  return (
    <Marker
      position={[alert.lat, alert.lon]}
      icon={icon}
      title={label}
      zIndexOffset={selected ? 1000 : level === "critical" ? 500 : 0}
      eventHandlers={handlers}
    />
  );
});

interface MoveMapProps {
  alerts: PlacedAlert[];
  selected?: PlacedAlert;
  filterKey: string;
  small: boolean;
}

/** Shows every alert of new filters, and flies to the one that is chosen. A new alert does not move the map. */
function MoveMap({ alerts, selected, filterKey, small }: MoveMapProps) {
  const map = useMap();
  const shown = useRef("");
  const { lat, lon } = selected ?? {};

  useEffect(() => {
    if (shown.current === filterKey || alerts.length === 0) return;
    const animate = shown.current !== "";
    shown.current = filterKey;
    const places = alerts.map((alert): [number, number] => [alert.lat, alert.lon]);
    showPlaces(map, places, { below: small ? map.getSize().y / 2 : 0, maxZoom: Math.max(map.getZoom(), CLOSE_ZOOM), small, animate });
  }, [map, alerts, filterKey, small]);

  useEffect(() => {
    if (lat === undefined || lon === undefined) return;
    const covered = small ? { below: DETAIL_BELOW } : { right: DETAIL };
    showPlaces(map, [[lat, lon]], { ...covered, maxZoom: Math.max(map.getZoom(), CLOSE_ZOOM), small, animate: true });
  }, [map, lat, lon, small]);
  return null;
}

export interface AlertsMapProps {
  alerts: Alert[];
  selectedId?: string;
  /** It changes with the filters. */
  filterKey: string;
  small: boolean;
  onSelect: (alert: Alert) => void;
}

export function AlertsMap({ alerts, selectedId, filterKey, small, onSelect }: AlertsMapProps) {
  const placed = alerts.filter(hasPlace);
  return (
    <section className="fp-map" aria-label={useTexts(ALERT_TEXTS).map}>
      <BaseMap center={QUITO} zoom={12}>
        <MoveMap alerts={placed} selected={placed.find(({ id }) => id === selectedId)} filterKey={filterKey} small={small} />
        {placed.map((alert) => (
          <AlertMarker key={alert.id} alert={alert} selected={alert.id === selectedId} onSelect={onSelect} />
        ))}
      </BaseMap>
    </section>
  );
}
