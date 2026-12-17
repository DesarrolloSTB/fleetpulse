import { useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import { fetchVehicles } from "./api";
import { useLiveStore } from "./liveStore";
import { VehicleForm } from "./VehicleForm";

export function App() {
  // TanStack Query: server data with cache, loading and error states.
  const vehicles = useQuery({ queryKey: ["vehicles"], queryFn: fetchVehicles });
  const { speedById, selectedId, setSpeed, select } = useLiveStore();

  // Fake live message every second (later: WebSocket channel vehicle.{id}.position).
  useEffect(() => {
    const t = setInterval(() => setSpeed("1", Math.round(40 + Math.random() * 40)), 1000);
    return () => clearInterval(t);
  }, [setSpeed]);

  return (
    <main style={{ padding: 32, display: "grid", gap: 24 }}>
      <h1>FleetPulse · FTW-25 spike</h1>
      <section>
        <h2>Vehicles (TanStack Query) and live speed (Zustand)</h2>
        {vehicles.isPending && <p>Loading…</p>}
        {vehicles.isError && <p>Could not load the vehicles.</p>}
        <ul>
          {vehicles.data?.map((v) => (
            <li key={v.id} onClick={() => select(v.id)}
                style={{ cursor: "pointer", fontWeight: v.id === selectedId ? 700 : 400 }}>
              {v.plate} · {v.model} · {speedById[v.id] ?? 0} km/h
            </li>
          ))}
        </ul>
        <p>Selected vehicle (Zustand): {selectedId ?? "none"}</p>
      </section>
      <VehicleForm />
    </main>
  );
}
