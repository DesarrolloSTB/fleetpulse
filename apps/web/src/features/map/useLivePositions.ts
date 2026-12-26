import { useEffect, useRef } from "react";
import { useQueryClient } from "@tanstack/react-query";
import type { Movement, Signal, Vehicle } from "../../model/vehicle";
import { useLiveTopics } from "../shared/useLiveTopics";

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
  gpsSignal?: Signal;
  mobileSignal?: Signal;
  movement?: Movement;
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
    const movement = message.movement ?? vehicle.live?.movement;
    // Same rule as core-api (FTW-195, FTW-313). A late position says nothing about now: keep the status.
    const status = online ? (ignition === false && !movement?.moving ? "PARKED" : "ONLINE") : vehicle.live?.status;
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
        gpsSignal: message.gpsSignal ?? vehicle.live?.gpsSignal,
        mobileSignal: message.mobileSignal ?? vehicle.live?.mobileSignal,
        movement,
        ...(!online && stoppedAt && { stoppedAt }),
      },
    };
  });
}

// View model of the live feed: it writes into the ["vehicles"] cache, so the list and the map move together.
export function useLivePositions(accessToken: string, vehicleIds: string[]): boolean {
  const queryClient = useQueryClient();
  // One cache write per animation frame: keep only the last message of each vehicle.
  const pending = useRef(new Map<string, PositionMessage>());
  const frame = useRef<number | null>(null);
  const refresh = () => void queryClient.invalidateQueries({ queryKey: ["vehicles"] });

  const connected = useLiveTopics<PositionMessage>(accessToken, vehicleIds.map((id) => `vehicle.${id}.position`), {
    onConnect: refresh,
    onMessage: (message) => {
      pending.current.set(message.vehicleId, message);
      frame.current ??= requestAnimationFrame(() => {
        const messages = [...pending.current.values()];
        pending.current.clear();
        frame.current = null;
        queryClient.setQueryData<Vehicle[]>(["vehicles"], (vehicles) =>
          messages.reduce((list, message) => applyPosition(list, message), vehicles));
      });
    },
  });
  useEffect(() => () => {
    if (frame.current !== null) cancelAnimationFrame(frame.current);
  }, []);

  // Also with the socket open: a vehicle that stops reporting sends no message (FTW-195).
  useEffect(() => {
    const timer = setInterval(() => void queryClient.invalidateQueries({ queryKey: ["vehicles"] }), POLL_MILLIS);
    return () => clearInterval(timer);
  }, [queryClient]);

  return connected;
}
