import { useState } from "react";
import alertIcon from "../../assets/alert.svg";
import smartphoneIcon from "../../assets/smartphone.svg";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { useTexts } from "../shared/language";
import { RowButton } from "../shared/RowButton";
import { SwitchCard } from "../shared/SwitchCard";
import { PHONE_GPS_TEXTS } from "./phoneGpsTexts";
import { useLinkedPhone } from "./useLinkedPhone";
import { usePhoneGps } from "./usePhoneGps";

interface Props {
  vehicleId: string;
  plate: string;
  /** The vehicle has a GPS: the phone is only its backup (FTW-289). */
  hasGps: boolean;
}

// View: one switch that makes this phone the GPS of the vehicle. The first time it asks, and it says whose phone stops (FTW-344).
export function PhoneGpsControls({ vehicleId, plate, hasGps }: Props) {
  const t = useTexts(PHONE_GPS_TEXTS);
  const gps = usePhoneGps();
  const [asking, setAsking] = useState<"link" | "unlink" | null>(null);
  const other = useLinkedPhone(vehicleId, asking === "link");
  if (!gps.available) return null;

  const { status, error } = gps;
  const linkedHere = !!status?.linked && status.plate === plate;
  const sending = linkedHere && status.state === "collecting";
  const text = sending
    ? t.sending
    : linkedHere
      ? t.stopped
      : status?.linked && status.plate
        ? t.linkedTo(status.plate)
        : (hasGps ? t.sendsBackup : t.sends)(plate);

  function change(on: boolean) {
    if (!on) void gps.stop();
    else if (linkedHere) void gps.start();
    else setAsking("link");
  }

  function confirm() {
    setAsking(null);
    if (asking === "link") void gps.link(vehicleId, plate);
    else void gps.unlink();
  }

  return (
    <>
      <SwitchCard
        icon={smartphoneIcon}
        title={t.title}
        text={text}
        error={error && (t.errors[error.split(":")[0]!] ?? t.failed)}
        on={sending}
        disabled={!status || gps.busy || other.asking}
        onChange={change}
      >
        {linkedHere && (
          <>
            {status.needsBattery ? (
              <>
                <p>{t.battery}</p>
                <RowButton label={t.allow} disabled={gps.busy} onClick={gps.askBattery} />
              </>
            ) : status.needsAutostart && (
              <>
                <p>{t.autostart}</p>
                <RowButton label={t.openSetting} disabled={gps.busy} onClick={gps.openAutostart} />
              </>
            )}
            <RowButton label={t.unlink} disabled={gps.busy} onClick={() => setAsking("unlink")} />
          </>
        )}
      </SwitchCard>
      {asking && !other.asking && (
        <ConfirmDialog
          title={asking === "link" ? t.use : t.unlink}
          message={asking === "link" ? (hasGps ? t.linkBackup : t.linkOnly)(plate) : t.unlinkQuestion(plate)}
          confirmLabel={asking === "link" ? t.confirm : t.unlink}
          danger={asking === "unlink"}
          onConfirm={confirm}
          onCancel={() => setAsking(null)}
        >
          {asking === "link" && other.owner && (
            <p className="fp-note" role="alert">
              <span className="fp-icon" style={{ maskImage: `url("${alertIcon}")` }} aria-hidden="true" />
              {t.otherPhone(other.owner, plate)}
            </p>
          )}
        </ConfirmDialog>
      )}
    </>
  );
}
