import { useEffect, useRef, useState } from "react";
import { Client } from "@stomp/stompjs";
import { useQueryClient } from "@tanstack/react-query";
import type { Vehicle } from "../../model/vehicle";
import { liveUrl } from "../../services/apiClient";

/** Message of the vehicle.{id}.position channel (FTW-60, Confluence 4.7). */
export interface PositionMessage {
  vehicleId: string;
  time: string;
  lat: number;
  lng: number;
  speed?: number;
  online?: boolean;
  /** Engine on/off (FTW-172). Absent when the device does not report it. */
  ignition?: boolean;
  /** Battery percent and power of the GPS (FTW-238). A position does not bring them. */
  battery?: number;
  powered?: boolean;
}

export const POLL_MILLIS = 15_000;

/** Puts one position into the cached vehicle list. */
function applyPosition(vehicles: Vehicle[] | undefined, message: PositionMessage): Vehicle[] | undefined {
  return vehicles?.map((vehicle) => {
    if (vehicle.id !== message.vehicleId) return vehicle;
    // A position from before the stop, or sent again, does not start the tracking (FTW-224).
    const stoppedAt = vehicle.live?.stoppedAt;
    const beforeStop = !!stoppedAt && Date.parse(message.time) <= Date.parse(stoppedAt);
    const online = !beforeStop && (message.online ?? true);
    // A device that does not report the engine must not erase the state already known.
    const ignition = message.ignition ?? vehicle.live?.ignition;
    // Same rule as core-api (FTW-195). A late position says nothing about now: keep the status.
    const status = online ? (ignition === false ? "PARKED" : "ONLINE") : vehicle.live?.status;
    return {
      ...vehicle,
      live: {
        lat: message.lat,
        lon: message.lng,
        speed: message.speed,
        online,
        status,
        recordedAt: message.time,
        ignition,
        battery: message.battery ?? vehicle.live?.battery,
        powered: message.powered ?? vehicle.live?.powered,
        ...(!online && stoppedAt && { stoppedAt }),
      },
    };
  });
}

// View model of the live feed: it writes into the ["vehicles"] cache, so the list and the map move together.
export function useLivePositions(accessToken: string, vehicleIds: string[]): boolean {
  const queryClient = useQueryClient();
  const [connected, setConnected] = useState(false);
  const ids = vehicleIds.join(",");
  // Keycloak renews the token every few minutes: the open socket stays, only a new connection needs it (FTW-217).
  const token = useRef(accessToken);
  useEffect(() => {
    token.current = accessToken;
  }, [accessToken]);

  useEffect(() => {
    if (ids === "") return;
    // One cache write per animation frame: keep only the last message of each vehicle.
    const pending = new Map<string, PositionMessage>();
    let raf: number | null = null;
    const flush = () => {
      raf = null;
      const messages = [...pending.values()];
      pending.clear();
      if (messages.length === 0) return;
      queryClient.setQueryData<Vehicle[]>(["vehicles"], (vehicles) =>
        messages.reduce((list, message) => applyPosition(list, message), vehicles));
    };
    const client = new Client({
      brokerURL: liveUrl(),
      beforeConnect: () => {
        client.connectHeaders = { Authorization: `Bearer ${token.current}` };
      },
      heartbeatIncoming: 10_000,
      heartbeatOutgoing: 10_000,
      reconnectDelay: 5_000,
      onConnect: () => {
        setConnected(true);
        // Redis pub/sub keeps no missed messages: read the current state again (FTW-60).
        void queryClient.invalidateQueries({ queryKey: ["vehicles"] });
        for (const id of ids.split(",")) {
          client.subscribe(`/topic/vehicle.${id}.position`, (frame) => {
            const message = JSON.parse(frame.body) as PositionMessage;
            pending.set(message.vehicleId, message);
            if (raf === null) raf = requestAnimationFrame(flush);
          });
        }
      },
      onWebSocketClose: () => setConnected(false),
    });
    client.activate();
    return () => {
      if (raf !== null) cancelAnimationFrame(raf);
      pending.clear();
      setConnected(false);
      void client.deactivate();
    };
  }, [ids, queryClient]);

  // Also with the socket open: a vehicle that stops reporting sends no message (FTW-195).
  useEffect(() => {
    const timer = setInterval(() => void queryClient.invalidateQueries({ queryKey: ["vehicles"] }), POLL_MILLIS);
    return () => clearInterval(timer);
  }, [queryClient]);

  return connected;
}
