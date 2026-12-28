import { useEffect, useRef, useState, type FormEvent } from "react";
import { useMutation } from "@tanstack/react-query";
import { Button, GlassPicker } from "@fleetpulse/ui";
import type { Me } from "../../model/user";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { saveFile } from "../../services/saveFile";
import { Dialog } from "../shared/Dialog";
import { useLanguage } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { FILE_TEXTS } from "./dialogTexts";
import { fetchHistoryFile } from "./fetchHistoryFile";
import { HISTORY_TEXTS } from "./texts";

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

const DATES: Dates[] = ["week", "month", "range"];

const daysBefore = (day: string, days: number) => new Date(Date.parse(day) - days * 86_400_000).toISOString().slice(0, 10);

// View: the vehicle and the dates of the Excel file (FTW-282).
export function DownloadDialog({ token, vehicles, me, min, max, onClose }: DownloadDialogProps) {
  const [language] = useLanguage();
  const t = HISTORY_TEXTS[language];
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
      const file = await fetchHistoryFile(token, me, chosen, from, to, language, (done, total) => {
        // After Cancel the server gets no more requests.
        if (!open.current) throw new Error("Canceled");
        setStreets(t.findingStreets(done, total));
      });
      // After Cancel nothing is saved.
      return open.current && saveFile(file, FILE_TEXTS[language].name(from, to));
    },
    onSuccess: (saved) => saved && onClose(),
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    download.mutate();
  }

  return (
    <Dialog
      title={t.downloadExcel}
      onClose={onClose}
      actions={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {SHARED_TEXTS[language].cancel}
          </Button>
          <Button type="submit" form="history-download" disabled={download.isPending}>
            {download.isPending ? t.preparing : t.download}
          </Button>
        </>
      }
    >
      <form id="history-download" onSubmit={submit}>
        <fieldset disabled={download.isPending}>
          <label>
            {t.vehicle}
            <select value={vehicle} onChange={(event) => setVehicle(event.target.value)}>
              <option value="">{t.allVehicles}</option>
              {vehicles.map(({ id, plate }) => (
                <option key={id} value={id}>
                  {plate}
                </option>
              ))}
            </select>
          </label>
          <GlassPicker
            label={t.dates}
            options={DATES.filter((value) => value !== "month" || month >= min).map((value) => ({ value, label: t[value] }))}
            value={dates}
            onChange={setDates}
          />
          {dates === "range" && (
            <>
              <label>
                {t.from}
                <input type="date" required min={min} max={end || max} value={start} onChange={(event) => setStart(event.target.value)} />
              </label>
              <label>
                {t.to}
                <input type="date" required min={start || min} max={max} value={end} onChange={(event) => setEnd(event.target.value)} />
              </label>
            </>
          )}
          {download.isPending && streets && <p role="status">{streets}</p>}
          {download.isError && (
            <p className="fp-panel__error" role="alert">
              {download.error instanceof ApiError && download.error.code === "HISTORY_OUTSIDE_PLAN"
                ? t.datesOutsidePlan
                : t.notPrepared}
            </p>
          )}
        </fieldset>
      </form>
    </Dialog>
  );
}
