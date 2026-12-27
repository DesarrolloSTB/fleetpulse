import { useState, type ReactNode } from "react";
import { Button } from "@fleetpulse/ui";
import { QRCodeSVG } from "qrcode.react";
import { useTexts } from "./language";
import { SHARED_TEXTS } from "./texts";

/** The share menu of the system. Some browsers and the Android app do not have it: there, to copy is the main action. */
const canSend = () => "share" in navigator;

function CopyButton({ url }: { url: string }) {
  const t = useTexts(SHARED_TEXTS);
  const [copied, setCopied] = useState(false);
  async function copy() {
    try {
      await navigator.clipboard.writeText(url);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }
  return (
    <Button type="button" variant={canSend() ? "secondary" : "primary"} onClick={() => void copy()}>
      {copied ? t.copied : t.copyLink}
    </Button>
  );
}

const reveal = (element: HTMLElement | null) => element?.scrollIntoView?.({ block: "nearest" });

export interface LinkQrProps {
  url: string;
  /** What the link opens, for screen readers. */
  to: string;
  /** Tells which link it is when there are more. */
  caption: string;
  detail?: string;
  /** The person just asked for it, and it can be out of view. */
  asked?: boolean;
  /** What is under the buttons. */
  children?: ReactNode;
}

/** The QR code of a link, with the ways to send it (FTW-280). */
export function LinkQr({ url, to, caption, detail, asked, children }: LinkQrProps) {
  const t = useTexts(SHARED_TEXTS);
  return (
    <div className="fp-share__qr" ref={asked ? reveal : undefined}>
      <QRCodeSVG value={url} size={200} marginSize={3} role="img" aria-label={t.qrCode(to)} />
      <p>
        <strong>{caption}</strong>
        {detail && <small>{detail}</small>}
      </p>
      <div className="fp-share__buttons">
        <CopyButton url={url} />
        {canSend() && (
          <Button type="button" onClick={() => void navigator.share({ url }).catch(() => {})}>
            {t.send}
          </Button>
        )}
      </div>
      {children}
    </div>
  );
}
