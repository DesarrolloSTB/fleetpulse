import { useState, type ReactNode } from "react";
import { QRCodeSVG } from "qrcode.react";
import checkIcon from "../../assets/check.svg";
import linkIcon from "../../assets/link.svg";
import shareIcon from "../../assets/share.svg";
import { useTexts } from "./language";
import { RowButton } from "./RowButton";
import { SHARED_TEXTS } from "./texts";

/** The share menu of the system. Some browsers and the Android app do not have it. */
const canSend = () => "share" in navigator;

function CopyRow({ url }: { url: string }) {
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
  return <RowButton icon={copied ? checkIcon : linkIcon} label={copied ? t.copied : t.copyLink} onClick={() => void copy()} />;
}

const reveal = (element: HTMLElement | null) => element?.scrollIntoView?.({ block: "nearest" });

export interface LinkQrProps {
  url: string;
  /** What the link opens, for screen readers. */
  to: string;
  /** Tells which link it is when there are more. */
  caption: string;
  detail?: ReactNode;
  /** The person just asked for it, and it can be out of view. */
  asked?: boolean;
  /** Rows before the ones of every link, and after them. */
  first?: ReactNode;
  children?: ReactNode;
}

/** The QR code of a link, with the ways to send it (FTW-280). */
export function LinkQr({ url, to, caption, detail, asked, first, children }: LinkQrProps) {
  const t = useTexts(SHARED_TEXTS);
  return (
    <div className="fp-share__qr" ref={asked ? reveal : undefined}>
      <QRCodeSVG value={url} size={200} marginSize={3} role="img" aria-label={t.qrCode(to)} />
      <p>
        <strong>{caption}</strong>
        {detail && <small>{detail}</small>}
      </p>
      <div className="fp-share__rows">
        {first}
        <CopyRow url={url} />
        {canSend() && <RowButton icon={shareIcon} label={t.send} onClick={() => void navigator.share({ url }).catch(() => {})} />}
        {children}
      </div>
    </div>
  );
}
