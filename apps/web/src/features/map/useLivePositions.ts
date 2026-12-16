import { useEffect, useState } from "react";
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
}

export const POLL_MILLIS = 15_000;

/** Puts one position into the cached vehicle list. */
function applyPosition(vehicles: Vehicle[] | undefined, message: PositionMessage): Vehicle[] | undefined {
  return vehicles?.map((vehicle) =>
    vehicle.id !== message.vehicleId
      ? vehicle
      : {
          ...vehicle,
          live: {
            lat: message.lat,
            lon: message.lng,
            speed: message.speed,
            online: message.online ?? true,
            recordedAt: message.time,
            // A device that does not report the engine must not erase the state already known.
            ignition: message.ignition ?? vehicle.live?.ignition,
          },
        },
  );
}

// View model of the live feed: it writes into the ["vehicles"] cache, so the list and the map move together.
export function useLivePositions(accessToken: string, vehicleIds: string[]): boolean {
  const queryClient = useQueryClient();
  const [connected, setConnected] = useState(false);
  const ids = vehicleIds.join(",");

  useEffect(() => {
    if (ids === "") return;
    const client = new Client({
      brokerURL: liveUrl(),
      connectHeaders: { Authorization: `Bearer ${accessToken}` },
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
            queryClient.setQueryData<Vehicle[]>(["vehicles"], (vehicles) => applyPosition(vehicles, message));
          });
        }
      },
      onWebSocketClose: () => setConnected(false),
    });
    client.activate();
    return () => {
      setConnected(false);
      void client.deactivate();
    };
  }, [accessToken, ids, queryClient]);

  // Fallback while the socket is down: read the list again every 15 s.
  useEffect(() => {
    if (connected) return;
    const timer = setInterval(() => void queryClient.invalidateQueries({ queryKey: ["vehicles"] }), POLL_MILLIS);
    return () => clearInterval(timer);
  }, [connected, queryClient]);

  return connected;
}
