import { CircleMarker, Polyline, Tooltip } from "react-leaflet";
import type { Position } from "../../services/historyService";
import { BaseMap } from "../map/BaseMap";
import { usePhone } from "../../shell/usePhone";
import { FitRoute } from "../map/FitRoute";
import { useTexts } from "../shared/language";
import { HISTORY_TEXTS } from "./texts";

type Line = [number, number][];

/** Pixels at the bottom of the map under the controls of the player. */
const PLAYER_HEIGHT = 80;
const PHONE_PLAYER_HEIGHT = 150;

// View: the line of the day, its ends and the current point of the player.
export function RouteMap({ line, point }: { line: Line; point: Position }) {
  const t = useTexts(HISTORY_TEXTS);
  return (
    <section className="fp-map fp-history__map" aria-label={t.map}>
      <BaseMap center={line[0]!} zoom={12}>
        <FitRoute line={line} covered={usePhone() ? PHONE_PLAYER_HEIGHT : PLAYER_HEIGHT} />
        <Polyline positions={line} className="fp-history__line" />
        <CircleMarker center={line[0]!} radius={6} className="fp-history__line">
          <Tooltip permanent direction="left">{t.start}</Tooltip>
        </CircleMarker>
        <CircleMarker center={line[line.length - 1]!} radius={6} className="fp-history__line">
          <Tooltip permanent direction="right">{t.end}</Tooltip>
        </CircleMarker>
        <CircleMarker center={[point.lat, point.lon]} radius={8} className="fp-marker--normal" />
      </BaseMap>
    </section>
  );
}
