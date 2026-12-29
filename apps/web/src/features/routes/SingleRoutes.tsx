import type { SavedRoute } from "../../model/trips";
import { useTexts } from "../shared/language";
import { KeepRoute } from "./KeepRoute";
import { RouteCard } from "./RouteCard";
import { SEARCH_TEXTS } from "./searchTexts";

export interface SingleRoutesProps {
  accessToken: string;
  routes: SavedRoute[];
  selectedId?: string;
  onToggle: (id: string) => void;
}

// View: the routes that were drawn for one trip. The admin decides which ones stay in Saved routes (FTW-360).
export function SingleRoutes({ accessToken, routes, selectedId, onToggle }: SingleRoutesProps) {
  const t = useTexts(SEARCH_TEXTS);
  if (routes.length === 0) return null;
  return (
    <details className="fp-single-routes">
      <summary>{t.singles(routes.length)}</summary>
      <p>{t.singlesText}</p>
      <ul className="fp-map-cards">
        {routes.map((route) => (
          <RouteCard key={route.id} route={route} open={route.id === selectedId} onToggle={() => onToggle(route.id)}>
            <KeepRoute accessToken={accessToken} route={route} />
          </RouteCard>
        ))}
      </ul>
    </details>
  );
}
