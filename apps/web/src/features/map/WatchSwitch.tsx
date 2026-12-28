import { useMutation, useQueryClient } from "@tanstack/react-query";
import eyeIcon from "../../assets/eye.svg";
import { unwatchVehicle, watchVehicle } from "../../services/vehicleService";
import { hourLabel, timeLabel } from "../shared/format";
import { useLanguage, type Language } from "../shared/language";
import { SwitchCard } from "../shared/SwitchCard";
import { MAP_TEXTS } from "./texts";

export interface WatchSwitchProps {
  vehicleId: string;
  /** Since when it watches. Not set while Watch is off. */
  since?: string;
  accessToken: string;
}

function sinceLabel(iso: string, language: Language): string {
  const today = new Date(iso).toDateString() === new Date().toDateString();
  return MAP_TEXTS[language].watchingSince((today ? hourLabel : timeLabel)(iso, language));
}

/** An alert opens when somebody moves the parked vehicle or starts its engine (FTW-313). */
export function WatchSwitch({ vehicleId, since, accessToken }: WatchSwitchProps) {
  const [language] = useLanguage();
  const t = MAP_TEXTS[language];
  const queryClient = useQueryClient();
  const { mutate, variables, isPending, isError } = useMutation({
    mutationFn: (on: boolean) => (on ? watchVehicle : unwatchVehicle)(accessToken, vehicleId),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ["vehicles"] }),
  });
  // The switch moves with the finger, and not when the server answers.
  const on = isPending ? variables : since !== undefined;
  return (
    <SwitchCard
      icon={eyeIcon}
      title={on && since ? sinceLabel(since, language) : t.watch}
      text={t.watchText}
      error={isError ? t.watchFailed : null}
      on={on}
      disabled={isPending}
      onChange={mutate}
    />
  );
}
