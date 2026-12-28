import { useMutation } from "@tanstack/react-query";
import checkIcon from "../../assets/check.svg";
import mailIcon from "../../assets/mail.svg";
import { ApiError } from "../../services/apiClient";
import { emailTripLink } from "../../services/tripService";
import { useTexts } from "../shared/language";
import { RowButton } from "../shared/RowButton";
import { TRIP_TEXTS } from "./texts";

export interface EmailRowProps {
  accessToken: string;
  tripId: string;
  tripRouteId: string;
  hasEmail?: boolean;
}

/** Sends the link to the email of the customer (FTW-347). */
export function EmailRow({ accessToken, tripId, tripRouteId, hasEmail }: EmailRowProps) {
  const t = useTexts(TRIP_TEXTS);
  const send = useMutation({ mutationFn: () => emailTripLink(accessToken, tripId, tripRouteId) });
  if (!hasEmail) return <p className="fp-share__note">{t.noEmail}</p>;
  const justSent = send.error instanceof ApiError && send.error.code === "EMAIL_JUST_SENT";
  return (
    <>
      <RowButton
        icon={send.isSuccess ? checkIcon : mailIcon}
        label={send.isSuccess ? t.emailSent : t.sendEmail}
        disabled={send.isPending}
        onClick={() => send.mutate()}
      />
      {send.isError && (
        <p className="fp-panel__error" role="alert">
          {justSent ? t.emailJustSent : t.emailNotSent}
        </p>
      )}
    </>
  );
}
