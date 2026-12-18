// Showcase of every @fleetpulse/ui component (FTW-54). Run: pnpm --filter @fleetpulse/ui showcase
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { Button, Card, MapLegend, StatusBadge, VehicleMapState } from "../src";
import "../src/styles.css";

function Showcase() {
  return (
    <main style={{ display: "grid", gap: 24, maxWidth: 720, margin: "40px auto", fontFamily: "var(--font-body)" }}>
      <h1 style={{ fontFamily: "var(--font-display)" }}>@fleetpulse/ui</h1>

      <Card title="Button">
        <div style={{ display: "flex", gap: 12 }}>
          <Button>Primary</Button>
          <Button variant="secondary">Secondary</Button>
          <Button disabled>Disabled</Button>
        </div>
      </Card>

      <Card title="StatusBadge">
        <div style={{ display: "flex", gap: 24 }}>
          <StatusBadge status="online" />
          <StatusBadge status="parked" />
          <StatusBadge status="offline" />
          <StatusBadge status="no-data" />
          <StatusBadge status="alert" />
        </div>
      </Card>

      <Card title="Card">A box for grouped content, with an optional title.</Card>

      <Card title="VehicleMapState">
        <div style={{ display: "flex", flexWrap: "wrap", gap: 12 }}>
          <VehicleMapState state="normal" />
          <VehicleMapState state="parked" />
          <VehicleMapState state="no-signal" />
          <VehicleMapState state="speeding" label="115 km/h" />
          <VehicleMapState state="engine-on" />
          <VehicleMapState state="sos" />
        </div>
      </Card>

      <Card title="MapLegend">
        <MapLegend headingLevel="h3" />
      </Card>
    </main>
  );
}

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <Showcase />
  </StrictMode>,
);
