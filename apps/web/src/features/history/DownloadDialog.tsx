import { useEffect, useRef, useState, type FormEvent } from "react";
import { useMutation } from "@tanstack/react-query";
import { Button, GlassPicker } from "@fleetpulse/ui";
import type { Me } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { saveFile } from "../../services/saveFile";
import { Dialog } from "../shared/Dialog";
import { fetchHistoryFile } from "./fetchHistoryFile";

export interface DownloadDialogProps {
  token: string;
  vehicles: Vehicle[];
  me: Me;
  /** Oldest day of the plan, and today. */
  min: string;
  max: string;
  onClose: () => void;
}

type Dates = "week" | "month" | "range";

const DATES: { value: Dates; label: string }[] = [
  { value: "week", label: "Last 7 days" },
  { value: "month", label: "Last 30 days" },
  { value: "range", label: "Choose dates" },
];

const daysBefore = (day: string, days: number) => new Date(Date.parse(day) - days * 86_400_000).toISOString().slice(0, 10);

// View: the vehicle and the dates of the Excel file (FTW-282).
export function DownloadDialog({ token, vehicles, me, min, max, onClose }: DownloadDialogProps) {
  const [vehicle, setVehicle] = useState("");
  const [dates, setDates] = useState<Dates>("week");
  const [start, setStart] = useState(daysBefore(max, 6));
  const [end, setEnd] = useState(max);
  const [streets, setStreets] = useState("");
  const month = daysBefore(max, 29);
  const open = useRef(true);

  useEffect(() => {
    open.current = true;
    return () => {
      open.current = false;
    };
  }, []);

  const download = useMutation({
    mutationFn: async () => {
      const from = { week: daysBefore(max, 6), month, range: start }[dates];
      const to = dates === "range" ? end : max;
      const chosen = vehicles.filter(({ id }) => !vehicle || id === vehicle);
      const file = await fetchHistoryFile(token, me, chosen, from, to, (done, total) => {
        // After Cancel the server gets no more requests.
        if (!open.current) throw new Error("Canceled");
        setStreets(`Finding the streets: ${done} of ${total}`);
      });
      // After Cancel nothing is saved.
      return open.current && saveFile(file, `fleetpulse-${from}-to-${to}.xlsx`);
    },
    onSuccess: (saved) => saved && onClose(),
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    download.mutate();
  }

  return (
    <Dialog
      title="Download Excel"
      onClose={onClose}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" form="history-download" disabled={download.isPending}>
            {download.isPending ? "Preparing the file…" : "Download"}
          </Button>
        </>
      }
    >
      <form id="history-download" onSubmit={submit}>
        <fieldset disabled={download.isPending}>
          <label>
            Vehicle
            <select value={vehicle} onChange={(event) => setVehicle(event.target.value)}>
              <option value="">All vehicles</option>
              {vehicles.map(({ id, plate }) => (
                <option key={id} value={id}>
                  {plate}
                </option>
              ))}
            </select>
          </label>
          <GlassPicker label="Dates" options={DATES.filter(({ value }) => value !== "month" || month >= min)} value={dates} onChange={setDates} />
          {dates === "range" && (
            <>
              <label>
                From
                <input type="date" required min={min} max={end || max} value={start} onChange={(event) => setStart(event.target.value)} />
              </label>
              <label>
                To
                <input type="date" required min={start || min} max={max} value={end} onChange={(event) => setEnd(event.target.value)} />
              </label>
            </>
          )}
          {download.isPending && streets && <p role="status">{streets}</p>}
          {download.isError && (
            <p className="fp-panel__error" role="alert">
              {download.error instanceof ApiError && download.error.code === "HISTORY_OUTSIDE_PLAN"
                ? "Your plan does not include these dates."
                : "Could not prepare the file. Try again."}
            </p>
          )}
        </fieldset>
      </form>
    </Dialog>
  );
}
