import { useEffect, useRef, useState } from "react";
import { Client } from "@stomp/stompjs";
import { liveUrl } from "../../services/apiClient";

export interface LiveHandlers<T> {
  /** Also after each reconnection: Redis pub/sub keeps no missed messages, so read the current state again (FTW-60). */
  onConnect: () => void;
  onMessage: (message: T) => void;
}

/** One connection to the live channel, open while there are topics. It says if it is connected. */
export function useLiveTopics<T>(accessToken: string, topics: string[], handlers: LiveHandlers<T>): boolean {
  const [connected, setConnected] = useState(false);
  const names = topics.join(",");
  // Keycloak renews the token every few minutes: the open socket stays, only a new connection needs it (FTW-217).
  const latest = useRef({ accessToken, ...handlers });
  useEffect(() => {
    latest.current = { accessToken, ...handlers };
  });

  useEffect(() => {
    if (names === "") return;
    const client = new Client({
      brokerURL: liveUrl(),
      beforeConnect: () => {
        client.connectHeaders = { Authorization: `Bearer ${latest.current.accessToken}` };
      },
      heartbeatIncoming: 10_000,
      heartbeatOutgoing: 10_000,
      reconnectDelay: 5_000,
      onConnect: () => {
        setConnected(true);
        latest.current.onConnect();
        for (const name of names.split(",")) {
          client.subscribe(`/topic/${name}`, (frame) => latest.current.onMessage(JSON.parse(frame.body) as T));
        }
      },
      onWebSocketClose: () => setConnected(false),
    });
    client.activate();
    return () => {
      setConnected(false);
      void client.deactivate();
    };
  }, [names]);

  return connected;
}
