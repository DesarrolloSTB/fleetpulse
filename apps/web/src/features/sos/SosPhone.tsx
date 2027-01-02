import { useEffect, useEffectEvent } from "react";
import { useQuery } from "@tanstack/react-query";
import { phoneGpsService as gps } from "../../services/phoneGpsService";
import { registerPhone } from "../../services/sosService";

async function register(accessToken: string) {
  const { phoneId } = await gps.startSos();
  if (!phoneId) return null;
  const { notifications } = await gps.checkPermissions();
  if (notifications === "prompt") await gps.requestPermissions(["notifications"]);
  await registerPhone(accessToken, phoneId);
  return phoneId;
}

interface SosPhoneProps {
  accessToken: string;
  /** Something is over the app: the question of the permission waits. */
  covered: boolean;
  /** The person touched the notification of an alert. */
  onOpen: (vehicleId: string) => void;
}

/** The Android app of an admin or an owner rings with an SOS (FTW-120) or a theft alert (FTW-354), also when it is closed. */
export function SosPhone({ accessToken, covered, onOpen }: SosPhoneProps) {
  const android = gps.isAvailable();
  useQuery({ queryKey: ["sosPhone"], queryFn: () => register(accessToken), enabled: android && !covered, staleTime: Infinity });

  const open = useEffectEvent(onOpen);
  useEffect(() => {
    if (!android) return;
    const look = async () => {
      if (document.hidden) return;
      const { vehicleId } = await gps.takeSos();
      if (vehicleId) open(vehicleId);
    };
    void look();
    document.addEventListener("visibilitychange", look);
    return () => document.removeEventListener("visibilitychange", look);
  }, [android]);
  return null;
}
