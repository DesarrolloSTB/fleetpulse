import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { simplifyRoute } from "@fleetpulse/wasm";
import type { Me } from "../../model/user";
import { fetchHistory } from "../../services/historyService";
import { fetchVehicles } from "../../services/vehicleService";

const localDay = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Guayaquil", year: "numeric", month: "2-digit", day: "2-digit" });
const days = { PERSONAL: 7, FLEET: 30, BUSINESS: 90 };

export function useHistory(token: string, plan: Me["plan"], initial?: string, initialDay?: string) {
  const now = Date.now();
  const max = localDay.format(now);
  const min = localDay.format(now - (days[plan] - 1) * 86_400_000);
  const [day, setDay] = useState(initialDay ?? max);
  const [selected, setSelected] = useState(initial);
  const vehicles = useQuery({ queryKey: ["vehicles"], queryFn: () => fetchVehicles(token) });
  const vehicle = vehicles.data?.find(v => v.id === selected)?.id ?? vehicles.data?.[0]?.id ?? "";
  const route = useQuery({
    queryKey: ["history", vehicle, day],
    enabled: Boolean(vehicle && day >= min && day <= max),
    queryFn: async () => {
      const points = await fetchHistory(token, vehicle, day);
      const coords = await simplifyRoute(points.flatMap(p => [p.lat, p.lon]), 5);
      const line: [number, number][] = [];
      for (let i = 0; i < coords.length; i += 2) line.push([coords[i]!, coords[i + 1]!]);
      return { points, line };
    },
    retry: false,
  });
  return { vehicles, route, vehicle, setSelected, day, setDay, min, max };
}
