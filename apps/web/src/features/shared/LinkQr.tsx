import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import { QRCodeSVG } from "qrcode.react";
import { useTexts } from "./language";
import { SHARED_TEXTS } from "./texts";

export function CopyButton({ url }: { url: string }) {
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
    <Button type="button" variant="secondary" onClick={() => void copy()}>
      {copied ? t.copied : t.copy}
    </Button>
  );
}

/** "See QR" of a long list draws the code out of view. */
const reveal = (element: HTMLElement | null) => element?.scrollIntoView?.({ block: "nearest" });

export interface LinkQrProps {
  url: string;
  /** What the link opens, for screen readers. */
  to: string;
  /** Tells which link it is when there are more. */
  caption: string;
}

/** The QR code of a link, with the ways to send it (FTW-280). */
export function LinkQr({ url, to, caption }: LinkQrProps) {
  const t = useTexts(SHARED_TEXTS);
  return (
    <div className="fp-share__qr" ref={reveal}>
      <strong>{caption}</strong>
      <QRCodeSVG value={url} size={200} marginSize={3} role="img" aria-label={t.qrCode(to)} />
      <div className="fp-share__buttons">
        <CopyButton url={url} />
        {/* The share menu of the system. Some browsers and the Android app do not have it. */}
        {"share" in navigator && (
          <Button type="button" variant="secondary" onClick={() => void navigator.share({ url }).catch(() => {})}>
            {t.share}
          </Button>
        )}
      </div>
    </div>
  );
}
