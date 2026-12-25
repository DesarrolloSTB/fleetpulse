import type { ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";
import { QRCodeSVG } from "qrcode.react";
import bellIcon from "../../assets/bell.svg";
import carIcon from "../../assets/car.svg";
import mapIcon from "../../assets/map.svg";
import truckIcon from "../../assets/truck.svg";
import userIcon from "../../assets/user.svg";
import type { Words } from "./texts";

export type CardId = "live" | "offRoute" | "tooFast" | "link" | "idle" | "notification" | "clock" | "maker" | "speed" | "stats" | "source";

interface RowProps {
  icon: string | ReactNode;
  color?: "live" | "alert" | "brand" | "plain";
  title: string;
  text: string;
  children?: ReactNode;
}

function Row({ icon, color = "live", title, text, children }: RowProps) {
  return (
    <div className="fp-step-card fp-glass" ref={liquidGlass}>
      <span className="fp-step-card__tile" data-color={color}>
        {typeof icon === "string" ? <span className="fp-icon" style={{ maskImage: `url("${icon}")` }} /> : icon}
      </span>
      <span className="fp-step-card__text">
        <strong>{title}</strong>
        <small>{text}</small>
      </span>
      {children}
    </div>
  );
}

const DAYS = [46, 72, 58, 88, 40, 66, 42];

/** An example of what the app shows. Nothing here can be pressed, so screen readers skip it. */
export function StepCard({ id, words }: { id: CardId; words: Words }) {
  const cards: Record<CardId, () => ReactNode> = {
    live: () => <Row icon={truckIcon} title="Truck 01" text={words.trip}><b className="fp-step-card__live">{words.live}</b></Row>,
    offRoute: () => <Row icon={bellIcon} color="alert" title={words.offRoute} text={words.left} />,
    tooFast: () => <Row icon={bellIcon} color="alert" title={words.tooFast} text={words.fast} />,
    link: () => (
      <Row icon={<QRCodeSVG value="FleetPulse" size={32} />} color="plain" title={words.delivery} text={words.noAccount}>
        <b className="fp-step-card__live">{words.live}</b>
      </Row>
    ),
    idle: () => <Row icon={truckIcon} color="plain" title="Truck 01" text={words.idle}><b className="fp-step-card__pill" data-color="brand">{words.start}</b></Row>,
    notification: () => (
      <Row icon={mapIcon} color="brand" title="FleetPulse" text={words.tracking}>
        <b className="fp-step-card__pill">SOS</b>
        <b className="fp-step-card__pill">{words.stop}</b>
      </Row>
    ),
    clock: () => <p className="fp-step-clock">14:32</p>,
    maker: () => <Row icon={mapIcon} color="brand" title="FleetPulse" text={words.allowed}><i className="fp-step-switch" /></Row>,
    speed: () => (
      <div className="fp-step-card fp-glass" ref={liquidGlass}>
        <span className="fp-step-card__field"><small>{words.speed}</small><strong>42 km/h</strong></span>
        <span className="fp-step-card__field"><small>{words.state}</small><strong>{words.live}</strong></span>
      </div>
    ),
    stats: () => (
      <div className="fp-step-card fp-step-card--stats fp-glass" ref={liquidGlass}>
        <span><strong>412 km</strong><small>{words.week}</small></span>
        <span className="fp-step-days">{DAYS.map((height, n) => <i key={n} style={{ height: `${height}%`, animationDelay: `${450 + n * 60}ms` }} />)}</span>
      </div>
    ),
    source: () => (
      <>
        <Row icon={userIcon} color="brand" title={words.phone} text={words.phoneText} />
        <Row icon={carIcon} title={words.gps} text={words.gpsText} />
      </>
    ),
  };
  return <div className="fp-step-cards" data-card={id} aria-hidden="true">{cards[id]()}</div>;
}
