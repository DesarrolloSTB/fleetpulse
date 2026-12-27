import { lazy, Suspense, useEffect, useState } from "react";
import { Button, GlassPicker, GlassSlider, liquidGlass } from "@fleetpulse/ui";
import type { Position } from "../../services/historyService";
import { clockLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { HISTORY_TEXTS } from "./texts";

const RouteMap = lazy(() => import("./RouteMap").then(({ RouteMap }) => ({ default: RouteMap })));

/** At 1x, one minute of the trip lasts one second. A stop never waits more than a second. */
const TRIP_SECONDS_PER_SECOND = 60;
const MAX_WAIT_MILLIS = 1000;
const RATES = [1, 4, 16].map((value) => ({ value, label: `${value}x` }));

export interface RoutePlayerProps {
  points: Position[];
  /** The simplified line that the map draws. */
  line: [number, number][];
}

// View: the route on the map, with the controls to play it (US-07).
export function RoutePlayer({ points, line }: RoutePlayerProps) {
  const [language] = useLanguage();
  const t = HISTORY_TEXTS[language];
  const [index, setIndex] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [rate, setRate] = useState(1);
  const last = points.length - 1;
  const current = Math.min(index, last);
  const point = points[current]!;
  const next = points[current + 1];

  useEffect(() => {
    if (!playing || !next) return;
    const gap = Date.parse(next.recordedAt) - Date.parse(point.recordedAt);
    const wait = Math.min(gap / TRIP_SECONDS_PER_SECOND, MAX_WAIT_MILLIS) / rate;
    const timer = window.setTimeout(() => {
      setIndex(current + 1);
      if (current + 1 === last) setPlaying(false);
    }, wait);
    return () => clearTimeout(timer);
  }, [playing, next, point, rate, current, last]);

  const toggle = () => {
    if (!next) setIndex(0);
    setPlaying(!playing);
  };

  return (
    <div className="fp-history__route">
      <Suspense fallback={<p role="status">{t.loadingMap}</p>}>
        <RouteMap line={line} point={point} />
      </Suspense>
      <div className="fp-history__player">
        {/* A layer of its own: glass inside glass only bends what is in the outer one. */}
        <span className="fp-history__glass fp-glass" ref={liquidGlass} aria-hidden="true" />
        <Button type="button" disabled={last === 0} onClick={toggle}>
          {playing ? t.pause : t.play}
        </Button>
        <GlassPicker label={t.playSpeed} options={RATES} value={rate} onChange={setRate} />
        <GlassSlider
          aria-label={t.position}
          min={0}
          max={last}
          value={current}
          onChange={(event) => {
            setPlaying(false);
            setIndex(Number(event.target.value));
          }}
        />
        <output>
          {clockLabel(point.recordedAt, language)} · {point.speed == null ? t.noSpeed : `${Math.round(point.speed)} km/h`}
        </output>
      </div>
    </div>
  );
}
