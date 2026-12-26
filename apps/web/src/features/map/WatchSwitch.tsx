import { useMutation, useQueryClient } from "@tanstack/react-query";
import eyeIcon from "../../assets/eye.svg";
import { unwatchVehicle, watchVehicle } from "../../services/vehicleService";
import { hourLabel, timeLabel } from "../shared/format";
import "./watchSwitch.css";

export interface WatchSwitchProps {
  vehicleId: string;
  /** Since when it watches. Not set while Watch is off. */
  since?: string;
  accessToken: string;
}

function sinceLabel(iso: string): string {
  const today = new Date(iso).toDateString() === new Date().toDateString();
  return `Watching since ${today ? hourLabel(iso) : timeLabel(iso)}`;
}

/** An alert opens when somebody moves the parked vehicle or starts its engine (FTW-313). */
export function WatchSwitch({ vehicleId, since, accessToken }: WatchSwitchProps) {
  const queryClient = useQueryClient();
  const { mutate, variables, isPending, isError } = useMutation({
    mutationFn: (on: boolean) => (on ? watchVehicle : unwatchVehicle)(accessToken, vehicleId),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ["vehicles"] }),
  });
  // The switch moves with the finger, and not when the server answers.
  const on = isPending ? variables : since !== undefined;
  return (
    <label className={`fp-watch${on ? " fp-watch--on" : ""}`}>
      <span className="fp-icon" style={{ maskImage: `url("${eyeIcon}")` }} aria-hidden="true" />
      <span className="fp-watch__text">
        <b>{on && since ? sinceLabel(since) : "Watch"}</b>
        {isError ? (
          <small role="alert">Could not change Watch. Try again.</small>
        ) : (
          <small>You get a critical alert if it moves or the engine starts</small>
        )}
      </span>
      <input type="checkbox" role="switch" checked={on} disabled={isPending} onChange={(event) => mutate(event.target.checked)} />
    </label>
  );
}
