import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { archiveVehicle } from "../../services/vehicleService";
import { ConfirmDialog } from "../shared/ConfirmDialog";
import { useLanguage, type Language } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { VEHICLE_DIALOG_TEXTS } from "./dialogTexts";

function errorMessage(error: unknown, language: Language): string {
  const t = VEHICLE_DIALOG_TEXTS[language];
  const code = error instanceof ApiError ? error.code : undefined;
  if (code === "VEHICLE_HAS_TRIPS") return t.hasTrips;
  if (code === "VEHICLE_HAS_SOS") return t.hasSos;
  if (code === "ACCOUNT_READ_ONLY") return SHARED_TEXTS[language].readOnly;
  return t.notArchived;
}

export interface ArchiveVehicleProps {
  accessToken: string;
  id: string;
  plate: string;
  onClose: () => void;
}

/** The question before a vehicle leaves the fleet (FTW-203). */
export function ArchiveVehicle({ accessToken, id, plate, onClose }: ArchiveVehicleProps) {
  const [language] = useLanguage();
  const t = VEHICLE_DIALOG_TEXTS[language];
  const queryClient = useQueryClient();
  const archive = useMutation({
    mutationFn: () => archiveVehicle(accessToken, id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["vehicles"] });
      onClose();
    },
  });
  return (
    <ConfirmDialog
      title={t.archiveTitle}
      message={t.archiveText(plate)}
      confirmLabel={t.archive}
      danger
      busy={archive.isPending}
      error={archive.isError ? errorMessage(archive.error, language) : null}
      onConfirm={() => archive.mutate()}
      onCancel={onClose}
    />
  );
}
